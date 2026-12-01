import { doc, getDoc, serverTimestamp, setDoc } from "firebase/firestore";
import { db } from "./firebase";
import { toKey } from "./date";

/**
 * Baseline wipe out cutoff: 1st November 2026 00:00:00.
 * Any legacy data (tasks, reports, logs) strictly prior to this wipe out is completely purged.
 */
export const BASELINE_CLEARED_AT = new Date("2026-11-01T00:00:00").getTime();

function appStateRef(uid) {
  return doc(db, "users", uid, "settings", "appState");
}

export async function loadAppState(uid) {
  if (!uid) return { dataClearedAt: BASELINE_CLEARED_AT, freshStartUnlocked: false };
  try {
    const snap = await getDoc(appStateRef(uid));
    if (!snap.exists()) return { dataClearedAt: BASELINE_CLEARED_AT, freshStartUnlocked: false };
    const data = snap.data() || {};
    const remote = Number(data.dataClearedAt) || 0;
    const freshStartUnlocked =
      typeof data.freshStartUnlocked === "boolean"
        ? data.freshStartUnlocked
        : remote > BASELINE_CLEARED_AT;
    return {
      dataClearedAt: Math.max(remote, BASELINE_CLEARED_AT),
      freshStartUnlocked,
    };
  } catch (err) {
    console.warn("Failed to load appState:", err);
    return { dataClearedAt: BASELINE_CLEARED_AT, freshStartUnlocked: false };
  }
}

/** Marks a full app wipe so other devices don't re-upload old local tasks. */
export async function markAppDataCleared(uid, clearedAt = Date.now()) {
  if (!uid) return clearedAt;
  const at = Math.max(Number(clearedAt) || Date.now(), BASELINE_CLEARED_AT);
  await setDoc(
    appStateRef(uid),
    {
      dataClearedAt: at,
      freshStartUnlocked: true,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  return at;
}

export function isCreatedAfterClear(item, clearedAt) {
  const cut = Math.max(Number(clearedAt) || 0, BASELINE_CLEARED_AT);
  if (!cut) return true;
  if (!item) return false;

  const cutDateKey = toKey(new Date(cut));

  // 1. If item has a dateKey or target date before cutDateKey, it belongs to the wiped era!
  const targetDate = item.dateKey || item.dueDate || (item.completedAt ? toKey(item.completedAt) : null);
  if (targetDate && targetDate < cutDateKey) {
    return false;
  }

  // 2. Check creation timestamp if present
  if (item.createdAt) {
    const created = new Date(item.createdAt).getTime();
    if (!Number.isNaN(created) && created <= cut) {
      return false;
    }
  }

  return true;
}
