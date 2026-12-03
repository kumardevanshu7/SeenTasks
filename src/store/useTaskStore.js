import { create } from "zustand";
import { persist } from "zustand/middleware";
import { v4 as uuid } from "uuid";
import { personaGuidance } from "../lib/persona";
import { todayKey, isBeforeToday } from "../lib/date";
import { auth } from "../lib/firebase";
import { batchShiftQuickTasksToToday, clearAllQuickTaskDocs, DEFAULT_WORKSPACE_ID, LABEL_COLORS, makeDefaultWorkspace, removeQuickLabelDoc, removeQuickTaskDoc, removeQuickWorkspaceDoc, upsertQuickLabel, upsertQuickTask, upsertQuickWorkspace, WORKSPACE_COLORS } from "../lib/quickTaskService";
import { applyAchievementsToFlows } from "../lib/flowAchievements";
import { clearAllFollowFlowDocs, DEFAULT_FLOW_CATEGORY_ID, FLOW_COLORS, flowCategories, flowColorValue, is1HrWorkCategoryName, is1HrWorkFlow, is1HrWorkFlowName, isFlowStepActiveOnDay, nextFlowCategoryColor, normalizeDaysOfWeek, pruneDuplicate1HrFlows, reorderAnyOrderInCategory, removeFollowFlowDoc, rollEverydayFlow, stepCategoryId, upsertFollowFlow } from "../lib/flowService";
import { markAppDataCleared, BASELINE_CLEARED_AT, isCreatedAfterClear } from "../lib/appStateService";
import { clearAllCollabDocs } from "../lib/collabService";
import { deleteGoogleTask } from "../lib/googleTasksService";
import { clearAllFocusSessionDocs, upsertFocusSession } from "../lib/focusSessionService";
import { upsertUserTask, removeUserTaskDoc, clearAllUserTaskDocs } from "../lib/taskService";
import { buildTimerSyncSignature, clearLiveTimerState, normalizeLiveTimerPayload, upsertLiveTimerState } from "../lib/timerSyncService";

const MAX_ITERATION = 10;

async function runAnalyze(title, description, persona, metadata = {}) {
  const { analyzeTask } = await import("../lib/aiAnalyzer");
  return analyzeTask(title, description, persona, metadata);
}

function isTaskAfterClear(task, clearedAt) {
  return isCreatedAfterClear(task, clearedAt);
}

async function getAuthenticatedUid() {
  if (auth.currentUser?.uid) return auth.currentUser.uid;
  if (typeof auth.authStateReady === "function") {
    try {
      await auth.authStateReady();
      return auth.currentUser?.uid || null;
    } catch {
      return null;
    }
  }
  return null;
}

function syncQuickUpsert(task) {
  if (!task) return;
  if (!isTaskAfterClear(task, useTaskStore.getState().dataClearedAt)) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertQuickTask(directUid, task).catch((err) => {
      console.warn("Quick task upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertQuickTask(uid, task).catch((err) => console.warn("Deferred quick task upsert failed:", err));
    }
  });
}

function syncQuickRemove(id) {
  if (!id) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    removeQuickTaskDoc(directUid, id).catch((err) => {
      console.warn("Quick task delete failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      removeQuickTaskDoc(uid, id).catch((err) => console.warn("Deferred quick task delete failed:", err));
    }
  });
}

function syncWorkspaceUpsert(workspace) {
  if (!workspace) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertQuickWorkspace(directUid, workspace).catch((err) => {
      console.warn("Workspace upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertQuickWorkspace(uid, workspace).catch((err) => console.warn("Deferred workspace upsert failed:", err));
    }
  });
}

function syncWorkspaceRemove(id) {
  if (!id) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    removeQuickWorkspaceDoc(directUid, id).catch((err) => {
      console.warn("Workspace delete failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      removeQuickWorkspaceDoc(uid, id).catch((err) => console.warn("Deferred workspace delete failed:", err));
    }
  });
}

function syncLabelUpsert(label) {
  if (!label) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertQuickLabel(directUid, label).catch((err) => {
      console.warn("Label upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertQuickLabel(uid, label).catch((err) => console.warn("Deferred label upsert failed:", err));
    }
  });
}

function syncLabelRemove(id) {
  if (!id) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    removeQuickLabelDoc(directUid, id).catch((err) => {
      console.warn("Label delete failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      removeQuickLabelDoc(uid, id).catch((err) => console.warn("Deferred label delete failed:", err));
    }
  });
}

function syncFlowUpsert(flow) {
  if (!flow) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertFollowFlow(directUid, flow).catch((err) => {
      console.warn("Flow upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertFollowFlow(uid, flow).catch((err) => console.warn("Deferred flow upsert failed:", err));
    }
  });
}

function syncFlowRemove(id) {
  if (!id) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    removeFollowFlowDoc(directUid, id).catch((err) => {
      console.warn("Flow delete failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      removeFollowFlowDoc(uid, id).catch((err) => console.warn("Deferred flow delete failed:", err));
    }
  });
}

function syncFocusSessionUpsert(session) {
  if (!session) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertFocusSession(directUid, session).catch((err) => {
      console.warn("Focus session upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertFocusSession(uid, session).catch((err) => console.warn("Deferred focus session upsert failed:", err));
    }
  });
}

let liveTimerSyncDebounce = null;
let lastPushedTimerSignature = "";

function scheduleLiveTimerSync(focusTimer, pausedTaskTimers, immediate = false) {
  const sig = buildTimerSyncSignature(focusTimer, pausedTaskTimers);
  if (sig === lastPushedTimerSignature) return;
  lastPushedTimerSignature = sig;

  const pushNow = () => {
    const directUid = auth.currentUser?.uid;
    const handleErr = (label, err) => {
      console.warn(label, err);
      if (lastPushedTimerSignature === sig) lastPushedTimerSignature = "";
    };
    if (directUid) {
      upsertLiveTimerState(directUid, focusTimer, pausedTaskTimers).catch((err) =>
        handleErr("Live timer sync failed:", err)
      );
      return;
    }
    getAuthenticatedUid().then((uid) => {
      if (uid) {
        upsertLiveTimerState(uid, focusTimer, pausedTaskTimers).catch((err) =>
          handleErr("Deferred live timer sync failed:", err)
        );
      } else if (lastPushedTimerSignature === sig) {
        lastPushedTimerSignature = "";
      }
    });
  };

  if (liveTimerSyncDebounce) {
    clearTimeout(liveTimerSyncDebounce);
    liveTimerSyncDebounce = null;
  }
  if (immediate) {
    pushNow();
  } else {
    liveTimerSyncDebounce = setTimeout(pushNow, 220);
  }
}

function syncTaskUpsert(task) {
  if (!task) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    upsertUserTask(directUid, task).catch((err) => {
      console.warn("Task upsert failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      upsertUserTask(uid, task).catch((err) => console.warn("Deferred task upsert failed:", err));
    }
  });
}

function syncTaskRemove(id) {
  if (!id) return;
  const directUid = auth.currentUser?.uid;
  if (directUid) {
    removeUserTaskDoc(directUid, id).catch((err) => {
      console.warn("Task delete failed:", err);
    });
    return;
  }
  getAuthenticatedUid().then((uid) => {
    if (uid) {
      removeUserTaskDoc(uid, id).catch((err) => console.warn("Deferred task delete failed:", err));
    }
  });
}

function makeTask({ title, description = "", dateKey = todayKey(), firstDateKey, assignedTo = null, assignedBy = null, analysis }) {
  return {
    id: uuid(),
    title,
    description,
    dateKey,
    firstDateKey: firstDateKey || dateKey,
    category: analysis.category,
    reasoning: analysis.reasoning,
    suggestedWindow: analysis.suggestedWindow,
    wellbeingNote: analysis.wellbeingNote,
    confidence: analysis.confidence,
    signals: analysis.signals || [],
    analyzedAt: analysis.analyzedAt,
    analysisSource: analysis.source,
    analysisModel: analysis.model,
    status: "active",
    iteration: 0,
    createdAt: new Date().toISOString(),
    completedAt: null,
    abortedAt: null,
    isBinTask: false,
    assignedTo,
    assignedBy,
  };
}

function makeIdleFocusTimer() {
  return {
    active: false,
    secondsLeft: 1500,
    durationSeconds: 1500,
    mode: "focus",
    running: false,
    targetEndTime: null,
    taskId: null,
    taskTitle: "",
    flowId: null,
    sessionId: null,
    extendedMinutes: 0,
    autoCompleted: false,
  };
}

export const useTaskStore = create(
  persist(
    (set, get) => ({
      tasks: [],
      quickTasks: [], // { id, title, done, dateKey, workspaceId, dueDate, labelIds[], labelId, createdAt, completedAt }
      quickWorkspaces: [makeDefaultWorkspace()],
      quickLabels: [], // { id, name, color, createdAt }
      followFlows: [], // { id, name, color, steps[], createdAt }
      activeWorkspaceId: DEFAULT_WORKSPACE_ID,
      dataClearedAt: BASELINE_CLEARED_AT,
      freshStartUnlocked: false,
      members: [], // { id, name, username, photoURL }
      persona: [], // selected trait ids from lib/persona.js
      soundEnabled: true,
      streakShields: { month: "", remaining: 2, usedDates: [] },
      customRewards: {}, // { [achievementId]: string }
      focusTimer: makeIdleFocusTimer(),
      pausedTaskTimers: {}, // { [taskId]: { secondsLeft, durationSeconds, mode, taskTitle, flowId, extendedMinutes } }
      focusHistory: [],
      googleTasksConnected: false,
      googleTasksToken: null,
      googleTasksTokenExpiresAt: null,
      googleTasksSyncing: false,
      lastGoogleSyncAt: null,
      googleTasksAutoSync: true,
      deletedGoogleTaskIds: [],

      setGoogleTasksAuth: (token, expiresInSeconds = 3600) => {
        const expiresAt = Date.now() + expiresInSeconds * 1000;
        set({
          googleTasksConnected: true,
          googleTasksToken: token,
          googleTasksTokenExpiresAt: expiresAt,
        });
      },

      disconnectGoogleTasks: () => {
        set({
          googleTasksConnected: false,
          googleTasksToken: null,
          googleTasksTokenExpiresAt: null,
          googleTasksSyncing: false,
        });
      },

      setGoogleTasksSyncing: (googleTasksSyncing) => set({ googleTasksSyncing }),

      recordGoogleSyncDone: () => set({ lastGoogleSyncAt: new Date().toISOString(), googleTasksSyncing: false }),

      setGoogleTasksAutoSync: (googleTasksAutoSync) => set({ googleTasksAutoSync }),

      setPersona: (persona) => set({ persona: Array.isArray(persona) ? persona : [] }),
      setSoundEnabled: (val) => set({ soundEnabled: Boolean(val) }),

      getStreakShields: () => {
        const m = todayKey().slice(0, 7);
        const s = get().streakShields;
        if (!s || s.month !== m) {
          return { month: m, remaining: 2, usedDates: [] };
        }
        return s;
      },

      useStreakShield: (dateKey) => {
        const m = todayKey().slice(0, 7);
        const current = get().getStreakShields();
        if (current.remaining <= 0 || current.usedDates.includes(dateKey)) return false;
        const next = {
          month: m,
          remaining: current.remaining - 1,
          usedDates: [...current.usedDates, dateKey],
        };
        set({ streakShields: next });
        return true;
      },

      setCustomReward: (achievementId, rewardText) =>
        set((s) => {
          const next = { ...(s.customRewards || {}) };
          if (rewardText && rewardText.trim()) {
            next[achievementId] = rewardText.trim();
          } else {
            delete next[achievementId];
          }
          return { customRewards: next };
        }),

      setFocusTimer: (updater) => {
        let syncArgs = null;
        let isUrgentSync = true;
        set((s) => {
          const prev = s.focusTimer || {};
          const prevSig = buildTimerSyncSignature(prev, s.pausedTaskTimers);
          const next =
            typeof updater === "function"
              ? updater(prev)
              : { ...prev, ...updater };

          const nextPaused = { ...(s.pausedTaskTimers || {}) };
          const prevDuration = Number(prev.durationSeconds) > 0
            ? Number(prev.durationSeconds)
            : (prev.mode === "oneHour" ? 3600 : prev.mode === "shortBreak" ? 300 : prev.mode === "longBreak" ? 900 : 1500);

          const prevRemaining = prev.running && prev.targetEndTime
            ? Math.max(0, Math.ceil((prev.targetEndTime - Date.now()) / 1000))
            : (typeof prev.secondsLeft === "number" ? prev.secondsLeft : prevDuration);

          // If switching away from an in-progress task, preserve its remaining time (unless explicitly aborted)
          if (next.abortedTaskId) {
            delete nextPaused[next.abortedTaskId];
            delete next.abortedTaskId;
          } else if (prev.taskId && next.taskId !== prev.taskId) {
            if (prevRemaining > 0 && (prevRemaining < prevDuration || prevDuration !== 3600)) {
              nextPaused[prev.taskId] = {
                secondsLeft: prevRemaining,
                durationSeconds: prevDuration,
                mode: prev.mode || "oneHour",
                taskTitle: prev.taskTitle || "",
                flowId: prev.flowId || null,
                extendedMinutes: prev.extendedMinutes || 0,
              };
            }
          }

          const nextDuration = Number(next.durationSeconds) > 0
            ? Number(next.durationSeconds)
            : (next.mode === "oneHour" ? 3600 : next.mode === "shortBreak" ? 300 : next.mode === "longBreak" ? 900 : 1500);

          if (next.running) {
            const taskChanged = next.taskId !== prev.taskId;
            const modeChanged = next.mode !== prev.mode;
            const justStarted = !prev.running && next.running;
            if (!next.targetEndTime || justStarted || taskChanged || modeChanged) {
              const sec = typeof next.secondsLeft === "number" ? next.secondsLeft : nextDuration;
              next.targetEndTime = Date.now() + sec * 1000;
            }
          } else {
            if (prev.running && prev.targetEndTime && next.taskId === prev.taskId && next.secondsLeft === prev.secondsLeft) {
              next.secondsLeft = prevRemaining;
            }
            next.targetEndTime = null;
          }

          // Keep paused map accurate for the current task
          if (next.taskId) {
            const nextLeft = typeof next.secondsLeft === "number" ? next.secondsLeft : nextDuration;
            if (nextLeft <= 0 || (!next.running && nextLeft >= nextDuration && nextDuration === 3600 && !next.active)) {
              delete nextPaused[next.taskId];
            } else if (!next.running && nextLeft > 0 && (nextLeft < nextDuration || nextDuration !== 3600)) {
              const existingPaused = nextPaused[next.taskId];
              nextPaused[next.taskId] = {
                secondsLeft: nextLeft,
                durationSeconds: nextDuration,
                mode: next.mode || "oneHour",
                taskTitle: next.taskTitle || "",
                flowId: next.flowId || null,
                extendedMinutes: next.extendedMinutes || 0,
                pausedDateKey: existingPaused?.pausedDateKey && !prev.running
                  ? existingPaused.pausedDateKey
                  : todayKey(),
              };
            }
          }

          const nextSig = buildTimerSyncSignature(next, nextPaused);
          if (nextSig !== prevSig) {
            syncArgs = [next, nextPaused];
            // Dial scrubbing while paused changes secondsLeft without changing task/running; debounce that slightly
            isUrgentSync = Boolean(
              next.running !== prev.running ||
              next.taskId !== prev.taskId ||
              next.active !== prev.active ||
              next.autoCompleted !== prev.autoCompleted
            );
          }

          return { focusTimer: next, pausedTaskTimers: nextPaused };
        });
        if (syncArgs) {
          scheduleLiveTimerSync(syncArgs[0], syncArgs[1], isUrgentSync);
        }
      },

      applyRemoteLiveTimer: (remote) => {
        if (!remote || typeof remote !== "object") return;
        const normalized = normalizeLiveTimerPayload(remote, remote.pausedTaskTimers);
        const computedLeft = normalized.running && normalized.targetEndTime
          ? Math.max(0, Math.ceil((normalized.targetEndTime - Date.now()) / 1000))
          : normalized.secondsLeft;

        const nextFocusTimer = {
          active: normalized.active,
          running: normalized.running && computedLeft > 0,
          mode: normalized.mode,
          taskId: normalized.taskId,
          taskTitle: normalized.taskTitle,
          flowId: normalized.flowId,
          durationSeconds: normalized.durationSeconds,
          secondsLeft: computedLeft,
          targetEndTime: normalized.running && computedLeft > 0 ? normalized.targetEndTime : null,
          sessionId: normalized.sessionId || null,
          extendedMinutes: normalized.extendedMinutes,
          autoCompleted: normalized.autoCompleted || (normalized.running && computedLeft <= 0),
        };
        const nextPaused = normalized.pausedTaskTimers || {};
        lastPushedTimerSignature = buildTimerSyncSignature(nextFocusTimer, nextPaused);
        set({
          focusTimer: nextFocusTimer,
          pausedTaskTimers: nextPaused,
        });
      },

      recordFocusSession: (entry) => {
        let recorded = null;
        set((s) => {
          const list = Array.isArray(s.focusHistory) ? s.focusHistory : [];
          const existingIdx = entry.id ? list.findIndex((x) => x.id === entry.id) : -1;
          const durMin = Number(entry.durationMinutes) || (entry.mode === "oneHour" ? 60 : 25);
          const extMin = Number(entry.extendedMinutes) || 0;
          const item = {
            id: entry.id || uuid(),
            taskId: entry.taskId || null,
            taskTitle: entry.taskTitle || "1 Hr Deep Work",
            flowId: entry.flowId || null,
            mode: entry.mode || "oneHour",
            durationMinutes: durMin,
            extendedMinutes: extMin,
            totalMinutes: durMin + extMin,
            completedAt: entry.completedAt || new Date().toISOString(),
            dateKey: entry.dateKey || todayKey(),
          };
          recorded = item;
          if (existingIdx >= 0) {
            const nextList = [...list];
            nextList[existingIdx] = item;
            return { focusHistory: nextList };
          }
          return { focusHistory: [item, ...list] };
        });
        if (recorded) syncFocusSessionUpsert(recorded);
        return recorded;
      },

      extendFocusTimer: (additionalMinutes) => {
        const mins = Number(additionalMinutes) || 5;
        const addSec = mins * 60;
        let syncedTimer = null;
        let syncedPaused = null;
        set((s) => {
          const prev = s.focusTimer || {};
          const currentLeft = typeof prev.secondsLeft === "number" && prev.secondsLeft > 0 ? prev.secondsLeft : 0;
          const nextSec = currentLeft + addSec;
          const newTargetEnd = Date.now() + nextSec * 1000;
          const newExtended = (prev.extendedMinutes || 0) + mins;
          const next = {
            ...prev,
            secondsLeft: nextSec,
            running: true,
            targetEndTime: newTargetEnd,
            extendedMinutes: newExtended,
            autoCompleted: true,
          };

          let updatedHistory = s.focusHistory;
          if (prev.sessionId && Array.isArray(s.focusHistory)) {
            updatedHistory = s.focusHistory.map((item) => {
              if (item.id === prev.sessionId) {
                const updated = {
                  ...item,
                  extendedMinutes: (item.extendedMinutes || 0) + mins,
                  totalMinutes: (item.durationMinutes || 60) + (item.extendedMinutes || 0) + mins,
                };
                syncFocusSessionUpsert(updated);
                return updated;
              }
              return item;
            });
          }

          syncedTimer = next;
          syncedPaused = s.pausedTaskTimers || {};
          return { focusTimer: next, focusHistory: updatedHistory };
        });
        if (syncedTimer) {
          scheduleLiveTimerSync(syncedTimer, syncedPaused, true);
        }
      },

      completeFlowStepDirect: (flowId, stepId) => {
        if (!flowId || !stepId) return false;
        const flow = (get().followFlows || []).find((f) => f.id === flowId);
        const step = flow?.steps?.find((st) => st.id === stepId);
        if (!step || step.done) return false;
        get().toggleFlowStep(flowId, stepId);
        return true;
      },

      // ---------- Quick tasks (manual checklist, synced to Firestore) ----------
      setQuickTasks: (quickTasks) =>
        set({ quickTasks: Array.isArray(quickTasks) ? quickTasks : [] }),

      setQuickWorkspaces: (quickWorkspaces) => {
        const list = Array.isArray(quickWorkspaces) && quickWorkspaces.length
          ? quickWorkspaces
          : [makeDefaultWorkspace()];
        set((s) => {
          const stillThere = list.some((w) => w.id === s.activeWorkspaceId);
          return {
            quickWorkspaces: list,
            activeWorkspaceId: stillThere ? s.activeWorkspaceId : DEFAULT_WORKSPACE_ID,
          };
        });
      },

      setQuickLabels: (quickLabels) =>
        set({ quickLabels: Array.isArray(quickLabels) ? quickLabels : [] }),

      setFollowFlows: (followFlows) => {
        const raw = Array.isArray(followFlows) ? followFlows : [];
        let prunedAny = false;
        const pruned = pruneDuplicate1HrFlows(raw, (dupId) => {
          prunedAny = true;
          syncFlowRemove(dupId);
        });
        set({ followFlows: pruned });
        if (prunedAny) {
          const primary = pruned.find((f) => is1HrWorkFlow(f));
          if (primary) syncFlowUpsert(primary);
        }
      },

      setActiveWorkspaceId: (id) =>
        set({ activeWorkspaceId: id || DEFAULT_WORKSPACE_ID }),

      /** Called by Firestore listener to replace board tasks from cloud. */
      setTasks: (tasks) =>
        set({ tasks: Array.isArray(tasks) ? tasks : [] }),

      /** Called by Firestore listener to replace focusHistory from cloud. */
      setFocusHistory: (focusHistory) =>
        set({ focusHistory: Array.isArray(focusHistory) ? focusHistory : [] }),

      applyRemoteDataClear: (clearedAt, freshStartUnlocked = true) => {
        const at = Math.max(Number(clearedAt) || 0, BASELINE_CLEARED_AT);
        set({
          dataClearedAt: at,
          freshStartUnlocked: Boolean(freshStartUnlocked),
          tasks: [],
          quickTasks: [],
          quickWorkspaces: [makeDefaultWorkspace()],
          quickLabels: [],
          followFlows: [],
          activeWorkspaceId: DEFAULT_WORKSPACE_ID,
          persona: [],
          streakShields: { month: "", remaining: 2, usedDates: [] },
          customRewards: {},
          members: [],
          connections: [],
          incomingRequests: [],
          assignedByMe: [],
          assignedToMe: [],
          focusHistory: [],
          focusTimer: makeIdleFocusTimer(),
          pausedTaskTimers: {},
        });
      },

      addQuickTask: ({ title, dateKey, workspaceId, dueDate, labelId, labelIds, description }) => {
        const clean = title?.trim();
        if (!clean) return null;
        const ws = workspaceId || get().activeWorkspaceId || DEFAULT_WORKSPACE_ID;
        const due = dueDate && String(dueDate).trim() ? String(dueDate).trim() : null;
        const normalizedLabelIds = Array.isArray(labelIds)
          ? labelIds.filter(Boolean).map((x) => String(x).trim()).filter(Boolean)
          : labelId && String(labelId).trim()
            ? [String(labelId).trim()]
            : [];
        const label = normalizedLabelIds[0] || null;
        const item = {
          id: uuid(),
          title: clean,
          description: description ? String(description).trim() : "",
          done: false,
          dateKey: dateKey || todayKey(),
          workspaceId: ws,
          dueDate: due,
          labelIds: normalizedLabelIds,
          labelId: label,
          createdAt: new Date().toISOString(),
          completedAt: null,
        };
        set((s) => ({ quickTasks: [item, ...s.quickTasks] }));
        syncQuickUpsert(item);
        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("trigger-google-sync"));
        }
        return item;
      },

      toggleQuickTask: (id) => {
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== id) return t;
            next = {
              ...t,
              done: !t.done,
              completedAt: !t.done ? new Date().toISOString() : null,
            };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("trigger-google-sync"));
        }
      },

      addQuickTaskLabel: (taskId, labelId) => {
        if (!taskId || !labelId) return;
        const nextLabel = String(labelId).trim();
        if (!nextLabel) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            const cur = Array.isArray(t.labelIds) ? t.labelIds : t.labelId ? [t.labelId] : [];
            if (cur.includes(nextLabel)) return t;
            const labelIds2 = [...cur, nextLabel];
            next = { ...t, labelIds: labelIds2, labelId: labelIds2[0] || null };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      removeQuickTaskLabel: (taskId, labelId) => {
        if (!taskId || !labelId) return;
        const target = String(labelId).trim();
        if (!target) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            const cur = Array.isArray(t.labelIds) ? t.labelIds : t.labelId ? [t.labelId] : [];
            if (!cur.includes(target)) return t;
            const labelIds2 = cur.filter((x) => x !== target);
            next = { ...t, labelIds: labelIds2, labelId: labelIds2[0] || null };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      clearQuickTaskLabels: (taskId) => {
        if (!taskId) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            next = { ...t, labelIds: [], labelId: null };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      updateQuickTask: (id, patch = {}) => {
        if (!id || !patch) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== id) return t;
            next = { ...t, ...patch };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      addSubtask: (taskId, text) => {
        if (!taskId || !text?.trim()) return;
        const clean = text.trim();
        const subId = `sub_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            const curSubs = Array.isArray(t.subtasks) ? t.subtasks : [];
            const newSub = { id: subId, text: clean, done: false, createdAt: new Date().toISOString() };
            next = { ...t, subtasks: [...curSubs, newSub] };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      toggleSubtask: (taskId, subtaskId) => {
        if (!taskId || !subtaskId) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            const curSubs = Array.isArray(t.subtasks) ? t.subtasks : [];
            const nextSubs = curSubs.map((st) =>
              st.id === subtaskId
                ? { ...st, done: !st.done, completedAt: !st.done ? new Date().toISOString() : null }
                : st
            );
            next = { ...t, subtasks: nextSubs };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      deleteSubtask: (taskId, subtaskId) => {
        if (!taskId || !subtaskId) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== taskId) return t;
            const curSubs = Array.isArray(t.subtasks) ? t.subtasks : [];
            next = { ...t, subtasks: curSubs.filter((st) => st.id !== subtaskId) };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
      },

      snoozeQuickTask: (id, newDateKey) => {
        if (!id || !newDateKey) return;
        let next = null;
        set((s) => ({
          quickTasks: s.quickTasks.map((t) => {
            if (t.id !== id) return t;
            next = {
              ...t,
              dateKey: newDateKey,
              dueDate: newDateKey,
            };
            return next;
          }),
        }));
        if (next) syncQuickUpsert(next);
        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("trigger-google-sync"));
        }
      },

      deleteQuickTask: (id) => {
        const state = get();
        const task = (state.quickTasks || []).find((t) => t.id === id);
        const gtId = task?.googleTaskId || (typeof id === "string" && id.startsWith("gt_") ? id.slice(3) : null);
        const gtListId = task?.googleListId || "@default";
        const token = state.googleTasksToken;
        const connected = state.googleTasksConnected;

        if (gtId) {
          const deletedList = Array.from(new Set([...(state.deletedGoogleTaskIds || []), gtId]));
          set({ deletedGoogleTaskIds: deletedList });

          if (connected && token) {
            deleteGoogleTask(token, gtListId, gtId).catch((err) =>
              console.warn("Immediate Google Task delete failed:", err)
            );
          }
        }

        set((s) => ({ quickTasks: s.quickTasks.filter((t) => t.id !== id) }));
        syncQuickRemove(id);

        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("trigger-google-sync"));
        }
      },

      addQuickWorkspace: ({ name, color }) => {
        const clean = name?.trim();
        if (!clean) return null;
        const picked = WORKSPACE_COLORS.find((c) => c.id === color || c.value === color);
        const colorValue = picked?.value || WORKSPACE_COLORS[0].value;
        const item = {
          id: uuid(),
          name: clean.slice(0, 40),
          color: colorValue,
          createdAt: new Date().toISOString(),
        };
        set((s) => ({
          quickWorkspaces: [...(s.quickWorkspaces || []), item],
          activeWorkspaceId: item.id,
        }));
        syncWorkspaceUpsert(item);
        return item;
      },

      renameQuickWorkspace: (id, name) => {
        const clean = name?.trim();
        if (!id || !clean || id === DEFAULT_WORKSPACE_ID) return;
        let next = null;
        set((s) => ({
          quickWorkspaces: (s.quickWorkspaces || []).map((w) => {
            if (w.id !== id) return w;
            next = { ...w, name: clean.slice(0, 40) };
            return next;
          }),
        }));
        if (next) syncWorkspaceUpsert(next);
      },

      /** Moves tasks into Personal, then removes the workspace. */
      deleteQuickWorkspace: (id) => {
        if (!id || id === DEFAULT_WORKSPACE_ID) return;
        const moved = [];
        set((s) => {
          const quickTasks = s.quickTasks.map((t) => {
            if ((t.workspaceId || DEFAULT_WORKSPACE_ID) !== id) return t;
            const next = { ...t, workspaceId: DEFAULT_WORKSPACE_ID };
            moved.push(next);
            return next;
          });
          return {
            quickTasks,
            quickWorkspaces: (s.quickWorkspaces || []).filter((w) => w.id !== id),
            activeWorkspaceId:
              s.activeWorkspaceId === id ? DEFAULT_WORKSPACE_ID : s.activeWorkspaceId,
          };
        });
        moved.forEach((t) => syncQuickUpsert(t));
        syncWorkspaceRemove(id);
      },

      addQuickLabel: ({ name, color }) => {
        const clean = name?.trim();
        if (!clean) return null;
        const picked = LABEL_COLORS.find((c) => c.id === color || c.value === color);
        const colorValue = picked?.value || LABEL_COLORS[0].value;
        const item = {
          id: uuid(),
          name: clean.slice(0, 28),
          color: colorValue,
          createdAt: new Date().toISOString(),
        };
        set((s) => ({ quickLabels: [...(s.quickLabels || []), item] }));
        syncLabelUpsert(item);
        return item;
      },

      deleteQuickLabel: (id) => {
        if (!id) return;
        const touched = [];
        const touchedFlows = [];
        set((s) => {
          const quickTasks = s.quickTasks.map((t) => {
            const cur = Array.isArray(t.labelIds) ? t.labelIds : t.labelId ? [t.labelId] : [];
            if (!cur.includes(id)) return t;
            const labelIds2 = cur.filter((x) => x !== id);
            const next = { ...t, labelIds: labelIds2, labelId: labelIds2[0] || null };
            touched.push(next);
            return next;
          });
          const followFlows = (s.followFlows || []).map((f) => {
            const cur = Array.isArray(f.labelIds) ? f.labelIds : [];
            if (!cur.includes(id)) return f;
            const next = { ...f, labelIds: cur.filter((x) => x !== id) };
            touchedFlows.push(next);
            return next;
          });
          return {
            quickTasks,
            followFlows,
            quickLabels: (s.quickLabels || []).filter((l) => l.id !== id),
          };
        });
        touched.forEach((t) => syncQuickUpsert(t));
        touchedFlows.forEach((f) => syncFlowUpsert(f));
        syncLabelRemove(id);
      },

      addFollowFlow: ({ name, color, repeat, startDate, endDate, labelIds, anyOrder, is1HrWork }) => {
        const clean = name?.trim();
        if (!clean) return null;
        const is1Hr = Boolean(is1HrWork || is1HrWorkFlowName(clean));
        if (is1Hr) {
          const existing = (get().followFlows || []).find((f) => is1HrWorkFlow(f));
          if (existing) {
            return existing;
          }
        }
        const picked = FLOW_COLORS.find((c) => c.id === color || c.value === color);
        const isDaily = repeat === "daily" || is1Hr;
        const labels = Array.isArray(labelIds)
          ? labelIds.filter(Boolean).map((x) => String(x).trim()).filter(Boolean)
          : [];
        const start =
          isDaily && typeof startDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(startDate)
            ? startDate
            : (isDaily ? todayKey() : null);
        const end =
          isDaily && typeof endDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(endDate)
            ? endDate
            : null;
        const item = {
          id: uuid(),
          name: is1Hr ? "1 Hr Work" : clean.slice(0, 48),
          color: flowColorValue(picked?.value || color || FLOW_COLORS[0].value),
          steps: [],
          categories: isDaily
            ? [{ id: DEFAULT_FLOW_CATEGORY_ID, name: "Main", color: "sky" }]
            : [],
          anyOrder: isDaily && (anyOrder !== undefined ? Boolean(anyOrder) : Boolean(is1HrWork)),
          repeat: isDaily ? "daily" : null,
          is1HrWork: is1Hr,
          dayKey: isDaily ? todayKey() : null,
          startDate: start,
          endDate: end,
          labelIds: labels,
          reports: [],
          achievements: [],
          createdAt: new Date().toISOString(),
        };
        set((s) => ({ followFlows: [item, ...(s.followFlows || [])] }));
        syncFlowUpsert(item);
        return item;
      },

      updateFollowFlow: (id, patch = {}) => {
        if (!id) return null;
        let next = null;
        let affectedQuickTasks = null;
        set((s) => {
          let updatedQuickTasks = s.quickTasks || [];
          const nextFlows = (s.followFlows || []).map((f) => {
            if (f.id !== id) return f;
            const updates = {};
            if (typeof patch.name === "string") {
              const clean = patch.name.trim();
              if (clean) updates.name = clean.slice(0, 48);
            }
            if (Object.prototype.hasOwnProperty.call(patch, "is1HrWork")) {
              updates.is1HrWork = Boolean(patch.is1HrWork);
            }
            if (Object.prototype.hasOwnProperty.call(patch, "startDate")) {
              const raw = patch.startDate;
              updates.startDate =
                typeof raw === "string" && /^\d{4}-\d{2}-\d{2}$/.test(raw)
                  ? raw
                  : null;
            }
            if (Object.prototype.hasOwnProperty.call(patch, "endDate")) {
              const raw = patch.endDate;
              const nextEnd =
                f.repeat === "daily" &&
                typeof raw === "string" &&
                /^\d{4}-\d{2}-\d{2}$/.test(raw)
                  ? raw
                  : null;
              updates.endDate = nextEnd;

              // Cascade to steps if nextEnd is set!
              if (nextEnd && Array.isArray(f.steps)) {
                const today = todayKey();
                updates.steps = f.steps.map((st) => {
                  // If step already ended before today or before nextEnd, preserve it!
                  const isArchived = Boolean(st.endDate && (st.endDate < today || st.endDate < nextEnd));
                  if (isArchived) return st;
                  // If step has no endDate or has an endDate further than nextEnd, cap it to nextEnd!
                  if (!st.endDate || st.endDate > nextEnd) {
                    return { ...st, endDate: nextEnd };
                  }
                  return st;
                });
              }

              // Cascade to open quickTasks matching flow labels
              const flowLabels = updates.labelIds || f.labelIds || [];
              if (nextEnd && flowLabels.length > 0 && Array.isArray(updatedQuickTasks)) {
                const modified = [];
                updatedQuickTasks = updatedQuickTasks.map((t) => {
                  if (t.done) return t; // Skip completed tasks
                  const matches =
                    (t.labelIds || []).some((lid) => flowLabels.includes(lid)) ||
                    flowLabels.includes(t.labelId);
                  if (!matches) return t;
                  if (!t.dueDate || t.dueDate > nextEnd) {
                    const ut = { ...t, dueDate: nextEnd };
                    modified.push(ut);
                    return ut;
                  }
                  return t;
                });
                if (modified.length > 0) {
                  affectedQuickTasks = modified;
                }
              }
            }
            if (Object.prototype.hasOwnProperty.call(patch, "labelIds")) {
              updates.labelIds = Array.isArray(patch.labelIds)
                ? patch.labelIds.filter(Boolean).map((x) => String(x).trim()).filter(Boolean)
                : [];
            }
            if (Object.prototype.hasOwnProperty.call(patch, "anyOrder")) {
              updates.anyOrder = f.repeat === "daily" && Boolean(patch.anyOrder);
            }
            next = { ...f, ...updates };
            return next;
          });

          return {
            followFlows: nextFlows,
            ...(affectedQuickTasks ? { quickTasks: updatedQuickTasks } : {}),
          };
        });

        if (next) syncFlowUpsert(next);
        if (affectedQuickTasks) {
          affectedQuickTasks.forEach((t) => syncQuickUpsert(t));
        }
        return next;
      },

      /** Archive yesterday + reset Everyday flows when the calendar day changes. */
      rollEverydayFlows: () => {
        const day = todayKey();
        const changedIds = new Set();
        set((s) => {
          const cleanFlows = pruneDuplicate1HrFlows(s.followFlows || [], (dupId) => syncFlowRemove(dupId));
          const rolled = cleanFlows.map((f) => {
            const result = rollEverydayFlow(f, day);
            if (result.changed) changedIds.add(result.flow.id);
            return result.flow;
          });
          const withBadges = applyAchievementsToFlows(
            rolled,
            get().getStreakShields?.()?.usedDates || [],
            { freshStartUnlocked: Boolean(get().freshStartUnlocked) }
          );
          withBadges.forEach((f, i) => {
            if (f !== rolled[i]) changedIds.add(f.id);
          });
          return { followFlows: withBadges };
        });
        const latest = useTaskStore.getState().followFlows || [];
        latest.filter((f) => changedIds.has(f.id)).forEach((f) => syncFlowUpsert(f));
        return changedIds.size;
      },

      deleteFollowFlow: (id) => {
        if (!id) return;
        set((s) => ({
          followFlows: (s.followFlows || []).filter((f) => f.id !== id),
        }));
        syncFlowRemove(id);
      },

      addFlowStep: (flowId, title, opts = {}) => {
        const clean = title?.trim();
        if (!flowId || !clean) return null;
        let next = null;
        const startDate =
          typeof opts.startDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(opts.startDate)
            ? opts.startDate
            : null;
        const endDate =
          typeof opts.endDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(opts.endDate)
            ? opts.endDate
            : null;
        const gap = Number(opts.gapDays);
        const gapDays = Number.isFinite(gap) && gap > 0 ? Math.min(30, Math.max(0, Math.round(gap))) : null;
        const daysOfWeek = normalizeDaysOfWeek(opts.daysOfWeek);
        const day = todayKey();
        const step = {
          id: uuid(),
          title: clean.slice(0, 120),
          done: false,
          completedAt: null,
          startDate,
          endDate,
          gapDays,
          daysOfWeek,
          categoryId: null,
          dateKey: day,
          carriedFrom: null,
          createdAt: new Date().toISOString(),
          isMandatory: Boolean(opts.isMandatory || opts.mandatory || opts.starred),
        };
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const cats = flowCategories(f);
            const categoryId =
              opts.categoryId && cats.some((c) => c.id === opts.categoryId)
                ? opts.categoryId
                : cats[0]?.id || DEFAULT_FLOW_CATEGORY_ID;
            const is1Hr = is1HrWorkFlow(f);
            const taskBank = is1Hr
              ? Array.from(new Set([...(Array.isArray(f.taskBank) ? f.taskBank : []), clean.slice(0, 120)]))
              : f.taskBank;
            next = { ...f, steps: [...(f.steps || []), { ...step, categoryId }], taskBank };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return step;
      },

      clearToday1HrSteps: (flowId) => {
        if (!flowId) return;
        let next = null;
        let syncPair = null;
        set((s) => {
          const nextPaused = { ...(s.pausedTaskTimers || {}) };
          let pausedChanged = false;
          Object.keys(nextPaused).forEach((tid) => {
            if (nextPaused[tid]?.flowId === flowId) {
              delete nextPaused[tid];
              pausedChanged = true;
            }
          });
          if (pausedChanged) syncPair = [s.focusTimer, nextPaused];
          return {
            pausedTaskTimers: nextPaused,
            followFlows: (s.followFlows || []).map((f) => {
              if (f.id !== flowId) return f;
              const bank = new Set(Array.isArray(f.taskBank) ? f.taskBank : []);
              (f.steps || []).forEach((st) => {
                const title = typeof st === "string" ? st : st?.title;
                if (title && title.trim()) bank.add(title.trim());
              });
              next = { ...f, steps: [], taskBank: Array.from(bank) };
              return next;
            }),
          };
        });
        if (next) syncFlowUpsert(next);
        if (syncPair) scheduleLiveTimerSync(syncPair[0], syncPair[1], true);
      },

      remove1HrTaskSuggestion: (flowId, title) => {
        if (!flowId || !title) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const target = title.trim().toLowerCase();
            const currentBank = Array.isArray(f.taskBank) ? f.taskBank : [];
            const filteredBank = currentBank.filter((t) => (typeof t === "string" ? t : t?.title || "").trim().toLowerCase() !== target);
            next = { ...f, taskBank: filteredBank };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      updateFlowStep: (flowId, stepId, patch = {}) => {
        if (!flowId || !stepId) return null;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = (f.steps || []).map((st) => {
              if (st.id !== stepId) return st;
              const updates = {};
              if (typeof patch.title === "string") {
                const clean = patch.title.trim();
                if (clean) updates.title = clean.slice(0, 120);
              }
              if (Object.prototype.hasOwnProperty.call(patch, "startDate")) {
                const raw = patch.startDate;
                updates.startDate =
                  typeof raw === "string" && /^\d{4}-\d{2}-\d{2}$/.test(raw) ? raw : null;
              }
              if (Object.prototype.hasOwnProperty.call(patch, "endDate")) {
                const raw = patch.endDate;
                updates.endDate =
                  typeof raw === "string" && /^\d{4}-\d{2}-\d{2}$/.test(raw) ? raw : null;
              }
              if (Object.prototype.hasOwnProperty.call(patch, "gapDays")) {
                const g = Number(patch.gapDays);
                updates.gapDays = Number.isFinite(g) && g > 0 ? Math.min(30, Math.max(0, Math.round(g))) : null;
              }
              if (Object.prototype.hasOwnProperty.call(patch, "daysOfWeek")) {
                updates.daysOfWeek = normalizeDaysOfWeek(patch.daysOfWeek);
              }
              if (Object.prototype.hasOwnProperty.call(patch, "isMandatory")) {
                updates.isMandatory = Boolean(patch.isMandatory);
              }
              return { ...st, ...updates };
            });
            next = { ...f, steps };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return next;
      },

      toggleFlowStepMandatory: (flowId, stepId) => {
        if (!flowId || !stepId) return null;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = (f.steps || []).map((st) => {
              if (st.id !== stepId) return st;
              const currentMandatory = Boolean(st.isMandatory || st.mandatory || st.starred);
              return {
                ...st,
                isMandatory: !currentMandatory,
                mandatory: !currentMandatory,
                starred: !currentMandatory,
              };
            });
            next = { ...f, steps };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return next;
      },

      batchUpdateFlowStepsMandatory: (flowId, stepIds = [], isMandatory = true) => {
        if (!flowId || !Array.isArray(stepIds) || stepIds.length === 0) return null;
        const idSet = new Set(stepIds);
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = (f.steps || []).map((st) => {
              if (!idSet.has(st.id)) return st;
              return {
                ...st,
                isMandatory: Boolean(isMandatory),
                mandatory: Boolean(isMandatory),
                starred: Boolean(isMandatory),
              };
            });
            next = { ...f, steps };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return next;
      },

      batchUpdateFlowStepsDates: (flowId, stepIds = [], { startDate, endDate, gapDays, daysOfWeek }) => {
        if (!flowId || !Array.isArray(stepIds) || stepIds.length === 0) return null;
        const idSet = new Set(stepIds);
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = (f.steps || []).map((st) => {
              if (!idSet.has(st.id)) return st;
              const updates = {};
              if (startDate !== undefined) {
                updates.startDate =
                  typeof startDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(startDate) ? startDate : null;
              }
              if (endDate !== undefined) {
                updates.endDate =
                  typeof endDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(endDate) ? endDate : null;
              }
              if (gapDays !== undefined) {
                const g = Number(gapDays);
                updates.gapDays = Number.isFinite(g) && g > 0 ? Math.min(30, Math.max(0, Math.round(g))) : null;
              }
              if (daysOfWeek !== undefined) {
                updates.daysOfWeek = normalizeDaysOfWeek(daysOfWeek);
              }
              return { ...st, ...updates };
            });
            next = { ...f, steps };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return next;
      },

      toggleFlowStep: (flowId, stepId) => {
        if (!flowId || !stepId) return;
        let next = null;
        const day = todayKey();
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = f.steps || [];
            const index = steps.findIndex((st) => st.id === stepId);
            if (index < 0) return f;
            const everyday = f.repeat === "daily";
            const anyOrder = everyday && Boolean(f.anyOrder);
            const cid = stepCategoryId(steps[index], f);
            if (everyday) {
              if (!isFlowStepActiveOnDay(steps[index], day)) return f;
              if (!anyOrder) {
                for (let i = 0; i < index; i += 1) {
                  if (stepCategoryId(steps[i], f) !== cid) continue;
                  if (!isFlowStepActiveOnDay(steps[i], day)) continue;
                  if (!steps[i].done) return f;
                }
              }
            } else {
              for (let i = 0; i < index; i += 1) {
                if (!steps[i].done) return f;
              }
            }
            const updated = steps.map((st) => {
              if (st.id !== stepId) return st;
              const done = !st.done;
              return {
                ...st,
                done,
                completedAt: done ? new Date().toISOString() : null,
              };
            });
            const unchecked = !updated[index].done;
            let finalSteps = updated;
            if (unchecked && !anyOrder) {
              finalSteps = updated.map((st, i) =>
                i > index && stepCategoryId(st, f) === cid
                  ? { ...st, done: false, completedAt: null }
                  : st
              );
            }
            let nextFlow = { ...f, steps: finalSteps };
            if (anyOrder) {
              nextFlow = {
                ...nextFlow,
                steps: reorderAnyOrderInCategory(nextFlow, cid),
              };
            }
            next = nextFlow;
            return next;
          }),
        }));
        if (next) {
          const all = applyAchievementsToFlows(
            (useTaskStore.getState().followFlows || []).map((f) => (f.id === next.id ? next : f)),
            get().getStreakShields?.()?.usedDates || [],
            { freshStartUnlocked: Boolean(get().freshStartUnlocked) }
          );
          next = all.find((f) => f.id === next.id) || next;
          const completedNow = Boolean((next.steps || []).find((st) => st.id === stepId)?.done);
          let syncPair = null;
          set((s) => {
            const nextPaused = { ...(s.pausedTaskTimers || {}) };
            const hadPaused = Boolean(nextPaused[stepId]);
            if (completedNow) delete nextPaused[stepId];
            if (completedNow && hadPaused) syncPair = [s.focusTimer, nextPaused];
            return {
              pausedTaskTimers: nextPaused,
              followFlows: (s.followFlows || []).map((f) => all.find((x) => x.id === f.id) || f),
            };
          });
          syncFlowUpsert(next);
          if (syncPair) scheduleLiveTimerSync(syncPair[0], syncPair[1], true);
          all.forEach((f) => {
            if (f.id !== next.id && f.repeat === "daily") syncFlowUpsert(f);
          });
        }
      },

      deleteFlowStep: (flowId, stepId) => {
        if (!flowId || !stepId) return;
        let next = null;
        let syncPair = null;
        set((s) => {
          const nextPaused = { ...(s.pausedTaskTimers || {}) };
          const hadPaused = Boolean(nextPaused[stepId]);
          delete nextPaused[stepId];
          if (hadPaused) syncPair = [s.focusTimer, nextPaused];
          return {
            pausedTaskTimers: nextPaused,
            followFlows: (s.followFlows || []).map((f) => {
              if (f.id !== flowId) return f;
              next = {
                ...f,
                steps: (f.steps || []).filter((st) => st.id !== stepId),
              };
              return next;
            }),
          };
        });
        if (next) syncFlowUpsert(next);
        if (syncPair) scheduleLiveTimerSync(syncPair[0], syncPair[1], true);
      },

      reorderFlowSteps: (flowId, fromIndex, toIndex, categoryId = null) => {
        if (!flowId || fromIndex === toIndex) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const steps = [...(f.steps || [])];
            let from = fromIndex;
            let to = toIndex;
            if (categoryId) {
              const idxs = [];
              steps.forEach((st, i) => {
                if (stepCategoryId(st, f) === categoryId) idxs.push(i);
              });
              from = idxs[fromIndex];
              to = idxs[toIndex];
              if (from == null || to == null) return f;
            }
            if (from < 0 || to < 0 || from >= steps.length || to >= steps.length) return f;
            const [moved] = steps.splice(from, 1);
            steps.splice(to, 0, moved);
            const anyOrder = f.repeat === "daily" && Boolean(f.anyOrder);
            if (anyOrder) {
              next = { ...f, steps };
              return next;
            }
            const cid = categoryId || stepCategoryId(moved, f);
            let sawOpen = false;
            const normalized = steps.map((st) => {
              if (stepCategoryId(st, f) !== cid) return st;
              if (sawOpen) return { ...st, done: false, completedAt: null };
              if (!st.done) {
                sawOpen = true;
                return st;
              }
              return st;
            });
            next = { ...f, steps: normalized };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      addFlowCategory: (flowId, name, color) => {
        const clean = name?.trim().slice(0, 32);
        if (!flowId || !clean) return null;
        let created = null;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId || f.repeat !== "daily") return f;
            const cats = flowCategories(f);
            const picked = FLOW_COLORS.find((c) => c.id === color || c.value === color);
            created = {
              id: uuid(),
              name: clean,
              color: picked?.id || nextFlowCategoryColor(cats),
            };
            next = { ...f, categories: [...cats, created] };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
        return created;
      },

      setFlowCategoryColor: (flowId, categoryId, color) => {
        const picked = FLOW_COLORS.find((c) => c.id === color || c.value === color);
        if (!flowId || !categoryId || !picked) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            next = {
              ...f,
              categories: flowCategories(f).map((c) =>
                c.id === categoryId ? { ...c, color: picked.id } : c
              ),
            };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      renameFlowCategory: (flowId, categoryId, name) => {
        const clean = name?.trim().slice(0, 32);
        if (!flowId || !categoryId || !clean) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            next = {
              ...f,
              categories: flowCategories(f).map((c) =>
                c.id === categoryId ? { ...c, name: clean } : c
              ),
            };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      deleteFlowCategory: (flowId, categoryId) => {
        if (!flowId || !categoryId) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== flowId) return f;
            const cats = flowCategories(f);
            if (cats.length <= 1) return f;
            const remaining = cats.filter((c) => c.id !== categoryId);
            const fallback = remaining[0].id;
            next = {
              ...f,
              categories: remaining,
              steps: (f.steps || []).map((st) =>
                stepCategoryId(st, f) === categoryId ? { ...st, categoryId: fallback } : st
              ),
            };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      renameFollowFlow: (id, name) => {
        const clean = name?.trim();
        if (!id || !clean) return;
        let next = null;
        set((s) => ({
          followFlows: (s.followFlows || []).map((f) => {
            if (f.id !== id) return f;
            next = { ...f, name: clean.slice(0, 48) };
            return next;
          }),
        }));
        if (next) syncFlowUpsert(next);
      },

      /** Wipe all task data, quick tasks, flows, rewards, and cloud docs for a completely fresh start. */
      resetAppData: async () => {
        const uid = auth.currentUser?.uid;
        const clearedAt = Math.max(Date.now(), BASELINE_CLEARED_AT);
        const wipe = {
          tasks: [],
          quickTasks: [],
          quickWorkspaces: [makeDefaultWorkspace()],
          quickLabels: [],
          followFlows: [],
          activeWorkspaceId: DEFAULT_WORKSPACE_ID,
          persona: [],
          streakShields: { month: "", remaining: 2, usedDates: [] },
          customRewards: {},
          members: [],
          connections: [],
          incomingRequests: [],
          assignedByMe: [],
          assignedToMe: [],
          googleTasksConnected: false,
          googleTasksToken: null,
          googleTasksTokenExpiresAt: null,
          googleTasksSyncing: false,
          deletedGoogleTaskIds: [],
          focusHistory: [],
          focusTimer: makeIdleFocusTimer(),
          pausedTaskTimers: {},
          dataClearedAt: clearedAt,
          freshStartUnlocked: true,
        };
        set(wipe);

        try {
          localStorage.removeItem("seentasks-qt-legacy-migrated");
        } catch {
          // ignore
        }

        if (!uid) return;
        try {
          await markAppDataCleared(uid, clearedAt);
          await clearAllQuickTaskDocs(uid);
          await clearAllFollowFlowDocs(uid);
          await clearAllCollabDocs(uid);
          await clearAllFocusSessionDocs(uid);
          await clearAllUserTaskDocs(uid);
          await clearLiveTimerState(uid);
        } catch (err) {
          set(wipe);
          throw err;
        }
        set(wipe);
      },

      /**
       * Shift all tasks to start fresh on Today (Refresh Day).
       * - Incomplete tasks before today have their date shifted to todayKey().
       * - Past completed tasks before today are purged so previous days have no clutter.
       * - Everyday flows have their past reports cleared and daily routines active for today.
       * - 1-hour work flows start with empty steps for today while preserving suggestions.
       * - Today becomes Day 1 / Refresh Day.
       */
      shiftAppDataToToday: async () => {
        const today = todayKey();
        const uid = auth.currentUser?.uid;

        // 1. Process quickTasks
        const currentQuickTasks = get().quickTasks || [];
        const updatedQuickTasks = [];
        const removedQuickTaskIds = [];

        currentQuickTasks.forEach((t) => {
          const isPast = !t.dateKey || isBeforeToday(t.dateKey) || t.dateKey < today;
          if (isPast) {
            if (t.done) {
              removedQuickTaskIds.push(t.id);
            } else {
              updatedQuickTasks.push({
                ...t,
                dateKey: today,
                dueDate: null,
                completedAt: null,
              });
            }
          } else {
            updatedQuickTasks.push(t);
          }
        });

        // 2. Process board tasks
        const currentTasks = get().tasks || [];
        const removedTaskIds = [];
        const updatedTasks = currentTasks
          .filter((t) => {
            const isPast = !t.dateKey || isBeforeToday(t.dateKey) || t.dateKey < today;
            if (isPast && t.status !== "active") {
              removedTaskIds.push(t.id);
              return false;
            }
            return true;
          })
          .map((t) => {
            const isPast = !t.dateKey || isBeforeToday(t.dateKey) || t.dateKey < today;
            if (isPast && t.status === "active") {
              return {
                ...t,
                dateKey: today,
                firstDateKey: today,
                iteration: 0,
              };
            }
            return t;
          });

        // 3. Process followFlows
        const currentFlows = pruneDuplicate1HrFlows(get().followFlows || [], (dupId) => syncFlowRemove(dupId));
        const updatedFlows = currentFlows.map((f) => {
          const is1Hr = is1HrWorkFlow(f);
          if (is1Hr) {
            const bank = new Set(Array.isArray(f.taskBank) ? f.taskBank : []);
            (f.steps || []).forEach((s) => {
              const val = typeof s === "string" ? s : s?.title;
              if (val && val.trim()) bank.add(val.trim());
            });
            return {
              ...f,
              steps: [],
              taskBank: Array.from(bank),
              reports: [],
              dayKey: today,
            };
          }
          const resetSteps = (f.steps || []).map((s) => ({
            ...s,
            done: false,
            completedAt: null,
          }));
          return {
            ...f,
            steps: resetSteps,
            reports: [],
            dayKey: today,
          };
        });

        // 4. Focus history: keep today
        const currentFocus = get().focusHistory || [];
        const updatedFocus = currentFocus.filter((h) => h.dateKey === today);

        // Update local state in Zustand immediately
        set({
          quickTasks: updatedQuickTasks,
          tasks: updatedTasks,
          followFlows: updatedFlows,
          focusHistory: updatedFocus,
        });

        // Sync with Firestore
        if (uid) {
          const shiftedTasksForCloud = updatedQuickTasks.filter((t) => t.dateKey === today);
          await batchShiftQuickTasksToToday(uid, shiftedTasksForCloud, removedQuickTaskIds).catch((err) => {
            console.warn("Batch shift quick tasks error:", err);
          });
          for (const taskId of removedTaskIds) {
            removeUserTaskDoc(uid, taskId).catch(() => {});
          }
          for (const t of updatedTasks) {
            if (t.dateKey === today) {
              upsertUserTask(uid, t).catch(() => {});
            }
          }
          for (const f of updatedFlows) {
            syncFlowUpsert(f);
          }
        }

        return {
          shiftedCount: updatedQuickTasks.filter((t) => t.dateKey === today).length,
          purgedCount: removedQuickTaskIds.length,
        };
      },

      // One Password — Firebase only; memory holds { question, answerHash, updatedAt }
      onePassword: null,
      setOnePassword: (onePassword) => {
        if (!onePassword?.question?.trim() || !onePassword?.answerHash?.trim()) {
          set({ onePassword: null });
          return;
        }
        set({
          onePassword: {
            question: String(onePassword.question).trim(),
            answerHash: String(onePassword.answerHash).trim(),
            updatedAt: onePassword.updatedAt || Date.now(),
          },
        });
      },
      clearOnePassword: () => set({ onePassword: null }),

      // Collaboration (Firestore-backed, kept in sync by useCollabSync)
      connections: [],
      incomingRequests: [],
      assignedByMe: [],
      assignedToMe: [],
      setConnections: (connections) => set({ connections }),
      setIncomingRequests: (incomingRequests) => set({ incomingRequests }),
      setAssignedByMe: (assignedByMe) => set({ assignedByMe }),
      setAssignedToMe: (assignedToMe) => set({ assignedToMe }),

      // ---------- Task CRUD ----------
      // dateKey lets the user add tasks to today or a previous day.
      addTask: async ({ title, description, dateKey }) => {
        if (!title?.trim()) return null;
        const cleanTitle = title.trim();
        const cleanDescription = description?.trim() || "";
        const targetDate = dateKey || todayKey();
        const analysis = await runAnalyze(cleanTitle, cleanDescription, personaGuidance(get().persona), { dateKey: targetDate });
        const task = makeTask({
          title: cleanTitle,
          description: cleanDescription,
          dateKey: targetDate,
          firstDateKey: targetDate,
          analysis,
        });
        set((state) => ({ tasks: [task, ...state.tasks] }));
        syncTaskUpsert(task);
        return { task, analysis };
      },

      completeTask: (id) => {
        let next = null;
        set((s) => ({
          tasks: s.tasks.map((t) => {
            if (t.id !== id) return t;
            next = { ...t, status: "completed", completedAt: new Date().toISOString() };
            return next;
          }),
        }));
        if (next) syncTaskUpsert(next);
      },

      reopenTask: (id) => {
        let next = null;
        set((s) => ({
          tasks: s.tasks.map((t) => {
            if (t.id !== id) return t;
            next = { ...t, status: "active", completedAt: null };
            return next;
          }),
        }));
        if (next) syncTaskUpsert(next);
      },

      abortTask: (id) => {
        let next = null;
        set((s) => ({
          tasks: s.tasks.map((t) => {
            if (t.id !== id) return t;
            next = { ...t, status: "aborted", abortedAt: new Date().toISOString() };
            return next;
          }),
        }));
        if (next) syncTaskUpsert(next);
      },

      // Restore from bin -> comes back as an active task today, labeled "Bin Task"
      restoreFromBin: (id) => {
        let next = null;
        set((s) => ({
          tasks: s.tasks.map((t) => {
            if (t.id !== id) return t;
            next = {
              ...t,
              status: "active",
              isBinTask: true,
              abortedAt: null,
              dateKey: todayKey(),
            };
            return next;
          }),
        }));
        if (next) syncTaskUpsert(next);
      },

      deleteForever: (id) => {
        set((s) => ({ tasks: s.tasks.filter((t) => t.id !== id) }));
        syncTaskRemove(id);
      },


      // ---------- Recall previous incomplete tasks ----------
      recallIncomplete: () => {
        const today = todayKey();
        set((s) => ({
          tasks: s.tasks.map((t) => {
            const isIncompleteFromPast =
              t.status === "active" && isBeforeToday(t.dateKey) && t.dateKey !== today;
            if (!isIncompleteFromPast) return t;
            return {
              ...t,
              dateKey: today,
              iteration: Math.min(t.iteration + 1, MAX_ITERATION),
            };
          }),
        }));
      },

      // ---------- Re-analyze (manual re-run of AI) ----------
      reanalyzeTask: async (id) => {
        const task = get().tasks.find((item) => item.id === id);
        if (!task) return null;
        const analysis = await runAnalyze(
          task.title,
          task.description,
          personaGuidance(get().persona),
          { dueDate: task.dueDate || null, dateKey: task.dateKey || null }
        );
        set((state) => ({
          tasks: state.tasks.map((item) => item.id === id ? {
            ...item,
            category: analysis.category,
            reasoning: analysis.reasoning,
            suggestedWindow: analysis.suggestedWindow,
            wellbeingNote: analysis.wellbeingNote,
            confidence: analysis.confidence,
            signals: analysis.signals || [],
            analyzedAt: analysis.analyzedAt,
            analysisSource: analysis.source,
            analysisModel: analysis.model,
          } : item),
        }));
        return analysis;
      },

      // ---------- Collaboration ----------
      addMember: ({ id, name, username = "", photoURL = "" }) => {
        if (!id || !name?.trim()) return;
        set((state) => state.members.some((member) => member.id === id) ? state : ({
          members: [...state.members, { id, name: name.trim(), username, photoURL }],
        }));
      },

      setMembers: (members) => set({ members }),

      removeMember: (id) =>
        set((state) => ({ members: state.members.filter((member) => member.id !== id) })),

      // ---------- Selectors (plain helpers, not reactive) ----------
      getTodayTasks: () => {
        const today = todayKey();
        return get().tasks.filter((t) => t.dateKey === today && t.status !== "aborted");
      },
      getBinTasks: () => get().tasks.filter((t) => t.status === "aborted"),
      getPastIncompleteCount: () => {
        const today = todayKey();
        return get().tasks.filter(
          (t) => t.status === "active" && isBeforeToday(t.dateKey) && t.dateKey !== today
        ).length;
      },
    }),
    {
      name: "seentasks-store",
      version: 4,
      partialize: (state) => ({
        // ── UI preferences (no Firestore collection yet) ──────────────────────
        soundEnabled: state.soundEnabled ?? true,
        activeWorkspaceId: state.activeWorkspaceId || DEFAULT_WORKSPACE_ID,
        persona: state.persona,
        streakShields: state.streakShields || { month: "", remaining: 2, usedDates: [] },
        customRewards: state.customRewards || {},

        // ── Sync metadata ─────────────────────────────────────────────────────
        // dataClearedAt is needed immediately on boot before Firestore responds
        dataClearedAt: state.dataClearedAt || 0,
        freshStartUnlocked: Boolean(state.freshStartUnlocked),

        // ── Google Tasks auth tokens (not stored in Firestore) ────────────────
        googleTasksConnected: Boolean(state.googleTasksConnected),
        googleTasksToken: state.googleTasksToken || null,
        googleTasksTokenExpiresAt: state.googleTasksTokenExpiresAt || null,
        lastGoogleSyncAt: state.lastGoogleSyncAt || null,
        googleTasksAutoSync: state.googleTasksAutoSync ?? true,
        deletedGoogleTaskIds: state.deletedGoogleTaskIds || [],

        // ── Focus timer running state (transient, not in Firestore) ───────────
        // Only keep it if it was actively running so user doesn't lose a timer on refresh
        focusTimer: state.focusTimer,
        pausedTaskTimers: state.pausedTaskTimers || {},

        // NOTE: tasks, quickTasks, quickWorkspaces, quickLabels, followFlows,
        //       focusHistory — all come from Firestore listeners.
        //       They are intentionally NOT persisted to localStorage.
      }),
      // Strip any stale keys and all Firestore-backed arrays from old snapshots
      merge: (persisted, current) => {
        const incoming = persisted && typeof persisted === "object" ? persisted : {};
        const {
          // Strip secrets / collaboration data
          onePassword: _op,
          quickDeletePassword: _qp,
          connections: _c,
          incomingRequests: _ir,
          assignedByMe: _ab,
          assignedToMe: _at,
          // Strip all Firestore-backed data arrays (should never be in localStorage now)
          tasks: _tasks,
          quickTasks: _qt,
          quickWorkspaces: _qw,
          quickLabels: _ql,
          followFlows: _ff,
          dailyMoods: _dm,
          focusHistory: _fh,
          members: _members,
          ...safe
        } = incoming;

        let restoredFocusTimer = safe.focusTimer || current.focusTimer;
        if (restoredFocusTimer && restoredFocusTimer.running && restoredFocusTimer.targetEndTime) {
          const rem = Math.max(0, Math.ceil((restoredFocusTimer.targetEndTime - Date.now()) / 1000));
          if (rem <= 0) {
            restoredFocusTimer = {
              ...restoredFocusTimer,
              secondsLeft: 0,
              running: false,
              targetEndTime: null,
            };
          } else {
            restoredFocusTimer = {
              ...restoredFocusTimer,
              secondsLeft: rem,
            };
          }
        }

        const effectiveDataClearedAt = Math.max(
          Number(safe.dataClearedAt) || 0,
          current.dataClearedAt || 0,
          BASELINE_CLEARED_AT
        );

        return {
          ...current,
          ...safe,
          dataClearedAt: effectiveDataClearedAt,
          freshStartUnlocked: Boolean(safe.freshStartUnlocked || effectiveDataClearedAt > BASELINE_CLEARED_AT),
          focusTimer: restoredFocusTimer,
          pausedTaskTimers: safe.pausedTaskTimers && typeof safe.pausedTaskTimers === "object" ? safe.pausedTaskTimers : {},
          // Always start with empty arrays — Firestore listeners will populate them
          tasks: [],
          quickTasks: [],
          quickWorkspaces: [makeDefaultWorkspace()],
          quickLabels: [],
          followFlows: [],
          focusHistory: [],
          members: [],
          onePassword: null,
          activeWorkspaceId: safe.activeWorkspaceId || DEFAULT_WORKSPACE_ID,
        };
      },
      migrate: (persisted, version) => {
        if (!persisted || typeof persisted !== "object") return persisted;
        const next = { ...persisted };
        // Always delete secrets
        delete next.onePassword;
        delete next.quickDeletePassword;
        // v4: remove all Firestore-backed arrays from localStorage
        delete next.tasks;
        delete next.quickTasks;
        delete next.quickWorkspaces;
        delete next.quickLabels;
        delete next.followFlows;
        delete next.dailyMoods;
        delete next.focusHistory;
        delete next.members;
        return next;
      },

    }
  )
);

export { MAX_ITERATION };
