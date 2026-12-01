import { useEffect } from "react";
import { useAuth } from "./useAuth";
import { useTaskStore } from "../store/useTaskStore";
import { BASELINE_CLEARED_AT, isCreatedAfterClear, loadAppState } from "../lib/appStateService";
import { toKey } from "../lib/date";
import {
  ensureDefaultWorkspace,
  listenQuickLabels,
  listenQuickTasks,
  listenQuickWorkspaces,
  migrateLocalQuickTasks,
  removeQuickTaskDoc,
} from "../lib/quickTaskService";
import {
  listenFollowFlows,
  pruneDuplicate1HrFlows,
  removeFollowFlowDoc,
  upsertFollowFlow,
} from "../lib/flowService";
import { listenUserTasks, migrateLocalUserTasks, removeUserTaskDoc } from "../lib/taskService";
import { listenFocusSessions } from "../lib/focusSessionService";
import { listenLiveTimerState, upsertLiveTimerState } from "../lib/timerSyncService";

const LEGACY_MIGRATE_FLAG = "seentasks-qt-legacy-migrated";

function readLegacyLocalQuickTasks() {
  if (typeof window === "undefined") return [];
  try {
    if (localStorage.getItem(LEGACY_MIGRATE_FLAG) === "1") return [];
    const raw = localStorage.getItem("seentasks-store");
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    const state = parsed?.state && typeof parsed.state === "object" ? parsed.state : parsed;
    return Array.isArray(state?.quickTasks) ? state.quickTasks.filter((t) => t?.id) : [];
  } catch {
    return [];
  }
}

function markLegacyMigrated() {
  try {
    localStorage.setItem(LEGACY_MIGRATE_FLAG, "1");
  } catch {
    // ignore
  }
}

export function useQuickTasksSync() {
  const { user, loading } = useAuth();
  const setQuickTasks = useTaskStore((s) => s.setQuickTasks);
  const setQuickWorkspaces = useTaskStore((s) => s.setQuickWorkspaces);
  const setQuickLabels = useTaskStore((s) => s.setQuickLabels);
  const setFollowFlows = useTaskStore((s) => s.setFollowFlows);
  const setTasks = useTaskStore((s) => s.setTasks);
  const setFocusHistory = useTaskStore((s) => s.setFocusHistory);
  const applyRemoteLiveTimer = useTaskStore((s) => s.applyRemoteLiveTimer);

  useEffect(() => {
    // Wait until Firebase Auth resolves so we don't clear the store prematurely
    if (loading) return undefined;

    if (!user?.uid) {
      setQuickTasks([]);
      setQuickWorkspaces([]);
      setQuickLabels([]);
      setFollowFlows([]);
      return undefined;
    }

    let active = true;
    const uid = user.uid;
    let unsubQuickTasks = null;
    let unsubSpaces = null;
    let unsubLabels = null;
    let unsubFlows = null;
    let unsubBoardTasks = null;
    let unsubFocusSessions = null;
    let unsubLiveTimer = null;
    let clearedAt = useTaskStore.getState().dataClearedAt || 0;

    (async () => {
      try {
        const remote = await loadAppState(uid);
        if (!active) return;
        clearedAt = Math.max(remote.dataClearedAt || 0, BASELINE_CLEARED_AT);
        const localCleared = useTaskStore.getState().dataClearedAt || 0;
        const remoteFreshStart = Boolean(remote.freshStartUnlocked);
        const localFreshStart = Boolean(useTaskStore.getState().freshStartUnlocked);

        if (clearedAt > localCleared) {
          useTaskStore.getState().applyRemoteDataClear(clearedAt, remoteFreshStart);
        } else {
          const patch = {};
          if (clearedAt > 0 && clearedAt !== localCleared) patch.dataClearedAt = clearedAt;
          if (remoteFreshStart && !localFreshStart) patch.freshStartUnlocked = true;
          if (Object.keys(patch).length > 0) useTaskStore.setState(patch);
        }

        const legacy = readLegacyLocalQuickTasks().filter((t) =>
          isCreatedAfterClear(t, clearedAt)
        );

        await ensureDefaultWorkspace(uid);
        if (legacy.length) {
          await migrateLocalQuickTasks(uid, legacy, clearedAt);
        }
        markLegacyMigrated();

        // Migrate local board tasks to Firestore (one-time on first sync)
        const localState = useTaskStore.getState();
        const localTasks = Array.isArray(localState.tasks) ? localState.tasks : [];
        if (localTasks.length) {
          await migrateLocalUserTasks(uid, localTasks, clearedAt).catch((err) =>
            console.warn("Board tasks migration failed:", err)
          );
        }
      } catch (err) {
        console.warn("Quick tasks bootstrap failed:", err);
      }

      if (!active) return;

      unsubSpaces = listenQuickWorkspaces(
        uid,
        (items) => {
          if (!active) return;
          setQuickWorkspaces(items);
        },
        (error) => console.warn("Workspaces listener error:", error)
      );

      unsubLabels = listenQuickLabels(
        uid,
        (items) => {
          if (!active) return;
          setQuickLabels(items);
        },
        (error) => console.warn("Labels listener error:", error)
      );

      unsubFlows = listenFollowFlows(
        uid,
        (items) => {
          if (!active) return;
          const cut = Math.max(useTaskStore.getState().dataClearedAt || 0, clearedAt || 0, BASELINE_CLEARED_AT);
          const cutDateKey = toKey(new Date(cut));

          // 1. Filter out flows created before cut
          const cloud = (items || [])
            .filter((f) => {
              if (!cut) return true;
              return isCreatedAfterClear(f, cut);
            })
            .map((f) => {
              // 2. Sanitize reports: strip any reports from before the wipe out cut date!
              if (cutDateKey && Array.isArray(f.reports)) {
                const cleanReports = f.reports.filter((r) => r.dateKey && r.dateKey >= cutDateKey);
                if (cleanReports.length !== f.reports.length) {
                  upsertFollowFlow(uid, { ...f, reports: cleanReports }).catch(() => {});
                }
                return { ...f, reports: cleanReports };
              }
              return f;
            });

          // Delete obsolete pre-cut flows from Firestore
          (items || []).forEach((f) => {
            if (!isCreatedAfterClear(f, cut)) {
              removeFollowFlowDoc(uid, f.id).catch(() => {});
            }
          });

          // Firestore is source of truth; avoid resurrecting deleted flows/steps
          const deduped = pruneDuplicate1HrFlows(cloud, (dupId) => {
            removeFollowFlowDoc(uid, dupId).catch((err) =>
              console.warn("Failed to remove duplicate 1hr flow doc:", err)
            );
          });
          setFollowFlows(deduped);
        },
        (error) => console.warn("Flows listener error:", error)
      );

      unsubQuickTasks = listenQuickTasks(
        uid,
        (items) => {
          if (!active) return;
          const cut = Math.max(useTaskStore.getState().dataClearedAt || 0, clearedAt || 0, BASELINE_CLEARED_AT);
          const cloud = (items || []).filter((t) => isCreatedAfterClear(t, cut));

          // Delete obsolete pre-cut tasks from Firestore
          (items || []).forEach((t) => {
            if (!isCreatedAfterClear(t, cut)) {
              removeQuickTaskDoc(uid, t.id).catch(() => {});
            }
          });

          // Firestore is source of truth; sort stably by descending creation date
          const sorted = [...cloud].sort((a, b) => {
            const ta = new Date(a?.createdAt || 0).getTime();
            const tb = new Date(b?.createdAt || 0).getTime();
            return tb - ta;
          });
          setQuickTasks(sorted);
        },
        (error) => console.warn("Quick tasks listener error:", error)
      );

      // Listen to board tasks (Today page tasks) in real time
      unsubBoardTasks = listenUserTasks(
        uid,
        (items) => {
          if (!active) return;
          const cut = Math.max(useTaskStore.getState().dataClearedAt || 0, clearedAt || 0, BASELINE_CLEARED_AT);
          const cloud = cut
            ? items.filter((t) => isCreatedAfterClear(t, cut))
            : items;

          // Delete obsolete pre-cut board tasks from Firestore
          (items || []).forEach((t) => {
            if (!isCreatedAfterClear(t, cut)) {
              removeUserTaskDoc(uid, t.id).catch(() => {});
            }
          });

          setTasks(cloud);
        },
        (error) => console.warn("Board tasks listener error:", error)
      );

      // Listen to focus sessions in real time — Firestore is source of truth
      // This prevents stale localStorage data from surviving a reset
      unsubFocusSessions = listenFocusSessions(
        uid,
        (items) => {
          if (!active) return;
          const cut = Math.max(useTaskStore.getState().dataClearedAt || 0, clearedAt || 0);
          const cloud = cut
            ? items.filter((s) => isCreatedAfterClear({ createdAt: s.completedAt }, cut))
            : items;
          setFocusHistory(cloud);
        },
        (error) => console.warn("Focus sessions listener error:", error)
      );

      unsubLiveTimer = listenLiveTimerState(
        uid,
        (remoteTimer) => {
          if (!active) return;
          applyRemoteLiveTimer(remoteTimer);
        },
        (error) => console.warn("Live timer sync listener error:", error),
        () => {
          if (!active) return;
          const st = useTaskStore.getState();
          const ft = st.focusTimer || {};
          const pausedMap = st.pausedTaskTimers || {};
          if (ft.active || ft.running || Object.keys(pausedMap).length > 0) {
            upsertLiveTimerState(uid, ft, pausedMap).catch(() => {});
          }
        }
      );
    })();

    return () => {
      active = false;
      unsubQuickTasks?.();
      unsubSpaces?.();
      unsubLabels?.();
      unsubFlows?.();
      unsubBoardTasks?.();
      unsubFocusSessions?.();
      unsubLiveTimer?.();
    };
  }, [user?.uid, loading, setQuickTasks, setQuickWorkspaces, setQuickLabels, setFollowFlows, setTasks, setFocusHistory, applyRemoteLiveTimer]);
}
