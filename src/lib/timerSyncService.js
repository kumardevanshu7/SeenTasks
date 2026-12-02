import { doc, onSnapshot, serverTimestamp, setDoc } from "firebase/firestore";
import { db } from "./firebase";

export const LIVE_TIMER_SETTING_ID = "liveTimer1hr";

export const LIVE_TIMER_CLIENT_ID =
  typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
    ? `web_${crypto.randomUUID().slice(0, 12)}`
    : `web_${Math.random().toString(36).slice(2, 14)}`;

function liveTimerDoc(uid) {
  return doc(db, "users", uid, "settings", LIVE_TIMER_SETTING_ID);
}

export function normalizePausedTaskTimers(raw) {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return {};
  const clean = {};
  Object.entries(raw).forEach(([taskId, item]) => {
    if (!taskId || !item || typeof item !== "object") return;
    const secLeft = Math.max(0, Math.round(Number(item.secondsLeft) || 0));
    const durSec = Math.max(60, Math.round(Number(item.durationSeconds) || 3600));
    if (secLeft <= 0) return;
    clean[taskId] = {
      taskId: String(item.taskId || taskId),
      taskTitle: String(item.taskTitle || "1 Hr Deep Work").slice(0, 140),
      secondsLeft: secLeft,
      durationSeconds: durSec,
      mode: String(item.mode || "oneHour"),
      flowId: item.flowId ? String(item.flowId) : null,
      extendedMinutes: Math.max(0, Math.round(Number(item.extendedMinutes) || 0)),
      pausedDateKey: typeof item.pausedDateKey === "string" && /^\d{4}-\d{2}-\d{2}$/.test(item.pausedDateKey)
        ? item.pausedDateKey
        : null,
    };
  });
  return clean;
}

export function normalizeLiveTimerPayload(focusTimer = {}, pausedTaskTimers = {}) {
  const durationSeconds = Math.max(60, Math.round(Number(focusTimer.durationSeconds) || 3600));
  const running = Boolean(focusTimer.running);
  const secondsLeft = Math.max(
    0,
    Math.round(
      typeof focusTimer.secondsLeft === "number" ? focusTimer.secondsLeft : durationSeconds
    )
  );
  const targetEndTime =
    running && Number(focusTimer.targetEndTime) > 0
      ? Math.round(Number(focusTimer.targetEndTime))
      : null;

  return {
    active: Boolean(focusTimer.active || running || (focusTimer.taskId && secondsLeft < durationSeconds)),
    running,
    mode: String(focusTimer.mode || "oneHour"),
    taskId: focusTimer.taskId ? String(focusTimer.taskId) : null,
    taskTitle: String(focusTimer.taskTitle || "1 Hr Deep Work").slice(0, 140),
    flowId: focusTimer.flowId ? String(focusTimer.flowId) : null,
    sessionId: focusTimer.sessionId ? String(focusTimer.sessionId) : null,
    durationSeconds,
    secondsLeft,
    targetEndTime,
    extendedMinutes: Math.max(0, Math.round(Number(focusTimer.extendedMinutes) || 0)),
    autoCompleted: Boolean(focusTimer.autoCompleted),
    pausedTaskTimers: normalizePausedTaskTimers(pausedTaskTimers),
  };
}

/**
 * Canonical signature for change detection.
 * Excludes per-second `secondsLeft` drift while `running === true` so countdown
 * ticks do not trigger Firestore writes.
 */
export function buildTimerSyncSignature(focusTimer = {}, pausedTaskTimers = {}) {
  const p = normalizeLiveTimerPayload(focusTimer, pausedTaskTimers);
  const sortedPaused = Object.keys(p.pausedTaskTimers)
    .sort()
    .map((k) => p.pausedTaskTimers[k]);
  return JSON.stringify({
    active: p.active,
    running: p.running,
    mode: p.mode,
    taskId: p.taskId,
    taskTitle: p.taskTitle,
    flowId: p.flowId,
    sessionId: p.sessionId,
    durationSeconds: p.durationSeconds,
    targetOrLeft: p.running ? p.targetEndTime : p.secondsLeft,
    extendedMinutes: p.extendedMinutes,
    autoCompleted: p.autoCompleted,
    paused: sortedPaused,
  });
}

export async function upsertLiveTimerState(uid, focusTimer, pausedTaskTimers) {
  if (!uid) return;
  const payload = normalizeLiveTimerPayload(focusTimer, pausedTaskTimers);
  await setDoc(liveTimerDoc(uid), {
    ...payload,
    sourceClientId: LIVE_TIMER_CLIENT_ID,
    updatedAtMs: Date.now(),
    updatedAt: serverTimestamp(),
  });
}

export async function clearLiveTimerState(uid) {
  if (!uid) return;
  await setDoc(liveTimerDoc(uid), {
    active: false,
    running: false,
    mode: "oneHour",
    taskId: null,
    taskTitle: "1 Hr Deep Work",
    flowId: null,
    sessionId: null,
    durationSeconds: 3600,
    secondsLeft: 3600,
    targetEndTime: null,
    extendedMinutes: 0,
    autoCompleted: false,
    pausedTaskTimers: {},
    sourceClientId: LIVE_TIMER_CLIENT_ID,
    updatedAtMs: Date.now(),
    updatedAt: serverTimestamp(),
  });
}

export function listenLiveTimerState(uid, onData, onError, onMissing = null) {
  if (!uid) return () => {};
  return onSnapshot(
    liveTimerDoc(uid),
    (snap) => {
      if (!snap.exists()) {
        onMissing?.();
        return;
      }
      const data = snap.data() || {};
      if (data.sourceClientId === LIVE_TIMER_CLIENT_ID) return;
      onData(data);
    },
    (err) => {
      console.warn("Live timer listener error:", err);
      onError?.(err);
    }
  );
}
