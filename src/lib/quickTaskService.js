import {
  collection,
  deleteDoc,
  doc,
  getDocs,
  onSnapshot,
  serverTimestamp,
  setDoc,
  writeBatch,
} from "firebase/firestore";
import { db } from "./firebase";

export const DEFAULT_WORKSPACE_ID = "personal";

/** Soft pastels for workspace theme cards */
export const WORKSPACE_COLORS = [
  { id: "pink", value: "#f3c4d4", ink: "#8a3d55" },
  { id: "purple", value: "#ddd0f2", ink: "#5b4588" },
  { id: "red", value: "#f5c8c4", ink: "#8f3d38" },
  { id: "green", value: "#cfe8d6", ink: "#3d6e4c" },
  { id: "yellow", value: "#f3e6b8", ink: "#7a6520" },
  { id: "brown", value: "#e6d3c4", ink: "#6e4e38" },
  { id: "blue", value: "#c9dff3", ink: "#355f82" },
  { id: "orange", value: "#fcd5b5", ink: "#8c4418" },
  { id: "teal", value: "#c4ece4", ink: "#23655b" },
  { id: "indigo", value: "#d4dcfa", ink: "#3b4887" },
];

/** Distinct accent chips for custom labels (organized by theme categories) */
export const LABEL_COLOR_CATEGORIES = [
  {
    id: "warm",
    name: "Warm & Vital",
    colors: [
      { id: "coral", value: "#ffe0d6", ink: "#b33a2b", name: "Coral" },
      { id: "crimson", value: "#fee2e2", ink: "#b91c1c", name: "Crimson" },
      { id: "orange", value: "#ffedd5", ink: "#c2410c", name: "Orange" },
      { id: "amber", value: "#ffe8c2", ink: "#9a5b00", name: "Amber" },
      { id: "gold", value: "#fef3c7", ink: "#b45309", name: "Gold" },
      { id: "rose", value: "#ffe4e6", ink: "#be123c", name: "Rose" },
    ],
  },
  {
    id: "nature",
    name: "Fresh & Nature",
    colors: [
      { id: "emerald", value: "#dcfce7", ink: "#15803d", name: "Emerald" },
      { id: "mint", value: "#ccfbf1", ink: "#115e59", name: "Mint" },
      { id: "teal", value: "#d2f4ef", ink: "#0f6e65", name: "Teal" },
      { id: "lime", value: "#ecfccb", ink: "#4d7c0f", name: "Lime" },
      { id: "sage", value: "#d1fae5", ink: "#065f46", name: "Sage" },
      { id: "forest", value: "#bbf7d0", ink: "#166534", name: "Forest" },
    ],
  },
  {
    id: "cool",
    name: "Cool & Calm",
    colors: [
      { id: "sky", value: "#e0f2fe", ink: "#0369a1", name: "Sky" },
      { id: "ocean", value: "#bae6fd", ink: "#0284c7", name: "Ocean" },
      { id: "indigo", value: "#dde3ff", ink: "#3d4ed8", name: "Indigo" },
      { id: "cobalt", value: "#dbeafe", ink: "#1d4ed8", name: "Cobalt" },
      { id: "ice", value: "#cffafe", ink: "#0e7490", name: "Ice" },
      { id: "periwinkle", value: "#e0e7ff", ink: "#4338ca", name: "Periwinkle" },
    ],
  },
  {
    id: "berry",
    name: "Berry & Violet",
    colors: [
      { id: "purple", value: "#f3e8ff", ink: "#7e22ce", name: "Purple" },
      { id: "lavender", value: "#ede9fe", ink: "#6d28d9", name: "Lavender" },
      { id: "fuchsia", value: "#fae8ff", ink: "#a21caf", name: "Fuchsia" },
      { id: "plum", value: "#f5d0fe", ink: "#86198f", name: "Plum" },
      { id: "berry", value: "#fce7f3", ink: "#9d174d", name: "Berry" },
      { id: "lilac", value: "#e9d5ff", ink: "#581c87", name: "Lilac" },
    ],
  },
  {
    id: "earth",
    name: "Earth & Minimal",
    colors: [
      { id: "slate", value: "#e2e8f0", ink: "#334155", name: "Slate" },
      { id: "sand", value: "#f5ebe0", ink: "#5c4033", name: "Sand" },
      { id: "clay", value: "#fae1dd", ink: "#7f4f46", name: "Clay" },
      { id: "taupe", value: "#e7e5e4", ink: "#44403c", name: "Taupe" },
      { id: "zinc", value: "#f4f4f5", ink: "#27272a", name: "Zinc" },
    ],
  },
];

export const LABEL_COLORS = LABEL_COLOR_CATEGORIES.flatMap((cat) =>
  cat.colors.map((c) => ({ ...c, category: cat.id, categoryName: cat.name }))
);

export function workspaceColorValue(color) {
  if (!color) return WORKSPACE_COLORS[6].value;
  const hit = WORKSPACE_COLORS.find((c) => c.id === color || c.value === color);
  return hit?.value || color;
}

export function workspaceColorInk(color) {
  if (!color) return WORKSPACE_COLORS[6].ink;
  const hit = WORKSPACE_COLORS.find((c) => c.id === color || c.value === color);
  return hit?.ink || "#4a4038";
}

export function labelColorValue(color) {
  if (!color) return LABEL_COLORS[0].value;
  const hit = LABEL_COLORS.find((c) => c.id === color || c.value === color);
  return hit?.value || color;
}

export function labelColorInk(color) {
  if (!color) return LABEL_COLORS[0].ink;
  const hit = LABEL_COLORS.find((c) => c.id === color || c.value === color);
  return hit?.ink || "#334155";
}

function quickTasksRef(uid) {
  return collection(db, "users", uid, "quickTasks");
}

function workspacesRef(uid) {
  return collection(db, "users", uid, "quickWorkspaces");
}

function labelsRef(uid) {
  return collection(db, "users", uid, "quickLabels");
}

export function makeDefaultWorkspace() {
  return {
    id: DEFAULT_WORKSPACE_ID,
    name: "Personal",
    color: WORKSPACE_COLORS[6].value,
    createdAt: "1970-01-01T00:00:00.000Z",
  };
}

export function normalizeWorkspace(id, data = {}) {
  return {
    id,
    name: (data.name || "Workspace").trim() || "Workspace",
    color: workspaceColorValue(data.color),
    createdAt: data.createdAt || new Date().toISOString(),
  };
}

export function normalizeQuickLabel(id, data = {}) {
  return {
    id,
    name: (data.name || "Label").trim() || "Label",
    color: labelColorValue(data.color),
    createdAt: data.createdAt || new Date().toISOString(),
  };
}

export function normalizeQuickTask(id, data = {}) {
  const rawLabelIds = Array.isArray(data.labelIds) ? data.labelIds : null;
  const labelIds = rawLabelIds
    ? rawLabelIds.filter(Boolean).map((x) => String(x))
    : data.labelId
      ? [String(data.labelId)]
      : [];

  const subtasks = Array.isArray(data.subtasks)
    ? data.subtasks.map((st) => ({
        id: st.id || `sub_${Math.random().toString(36).slice(2, 8)}`,
        text: String(st.text || "").trim(),
        done: Boolean(st.done),
        createdAt: st.createdAt || new Date().toISOString(),
        completedAt: st.completedAt || null,
      }))
    : [];

  return {
    id,
    title: data.title || "",
    description: data.description || "",
    done: Boolean(data.done),
    dateKey: data.dateKey || "",
    workspaceId: data.workspaceId || DEFAULT_WORKSPACE_ID,
    dueDate: data.dueDate || null,
    // New: supports multiple labels
    labelIds,
    // Back-compat: keep old single field too (first label only)
    labelId: data.labelId || labelIds[0] || null,
    subtasks,
    createdAt: data.createdAt || new Date().toISOString(),
    completedAt: data.completedAt || null,
  };
}

export function listenQuickTasks(uid, cb, onError) {
  return onSnapshot(
    quickTasksRef(uid),
    (snap) => {
      const items = snap.docs
        .map((d) => normalizeQuickTask(d.id, d.data()))
        .sort((a, b) => new Date(b?.createdAt || 0).getTime() - new Date(a?.createdAt || 0).getTime());
      cb(items);
    },
    (error) => onError?.(error)
  );
}

export function listenQuickWorkspaces(uid, cb, onError) {
  return onSnapshot(
    workspacesRef(uid),
    (snap) => {
      const items = snap.docs.map((d) => normalizeWorkspace(d.id, d.data()));
      const hasDefault = items.some((w) => w.id === DEFAULT_WORKSPACE_ID);
      const list = hasDefault ? items : [makeDefaultWorkspace(), ...items];
      list.sort((a, b) => {
        if (a.id === DEFAULT_WORKSPACE_ID) return -1;
        if (b.id === DEFAULT_WORKSPACE_ID) return 1;
        return new Date(a?.createdAt || 0).getTime() - new Date(b?.createdAt || 0).getTime();
      });
      cb(list);
    },
    (error) => onError?.(error)
  );
}

export function listenQuickLabels(uid, cb, onError) {
  return onSnapshot(
    labelsRef(uid),
    (snap) => {
      const items = snap.docs
        .map((d) => normalizeQuickLabel(d.id, d.data()))
        .sort((a, b) => new Date(a?.createdAt || 0).getTime() - new Date(b?.createdAt || 0).getTime());
      cb(items);
    },
    (error) => onError?.(error)
  );
}

export async function ensureDefaultWorkspace(uid) {
  if (!uid) return;
  await setDoc(
    doc(db, "users", uid, "quickWorkspaces", DEFAULT_WORKSPACE_ID),
    {
      name: "Personal",
      color: WORKSPACE_COLORS[6].value,
      createdAt: "1970-01-01T00:00:00.000Z",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function upsertQuickWorkspace(uid, workspace) {
  if (!uid || !workspace?.id) return;
  await setDoc(
    doc(db, "users", uid, "quickWorkspaces", workspace.id),
    {
      name: workspace.name || "Workspace",
      color: workspaceColorValue(workspace.color),
      createdAt: workspace.createdAt || new Date().toISOString(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function removeQuickWorkspaceDoc(uid, workspaceId) {
  if (!uid || !workspaceId || workspaceId === DEFAULT_WORKSPACE_ID) return;
  await deleteDoc(doc(db, "users", uid, "quickWorkspaces", workspaceId));
}

export async function upsertQuickLabel(uid, label) {
  if (!uid || !label?.id) return;
  await setDoc(
    doc(db, "users", uid, "quickLabels", label.id),
    {
      name: label.name || "Label",
      color: labelColorValue(label.color),
      createdAt: label.createdAt || new Date().toISOString(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function removeQuickLabelDoc(uid, labelId) {
  if (!uid || !labelId) return;
  await deleteDoc(doc(db, "users", uid, "quickLabels", labelId));
}

export async function upsertQuickTask(uid, task) {
  if (!uid || !task?.id) return;

  const labelIds = Array.isArray(task.labelIds)
    ? task.labelIds.filter(Boolean).map((x) => String(x))
    : task.labelId
      ? [String(task.labelId)]
      : [];

  const labelId = task.labelId || labelIds[0] || null;

  await setDoc(
    doc(db, "users", uid, "quickTasks", task.id),
    {
      title: task.title || "",
      description: task.description || "",
      done: Boolean(task.done),
      dateKey: task.dateKey || "",
      workspaceId: task.workspaceId || DEFAULT_WORKSPACE_ID,
      dueDate: task.dueDate || null,
      labelIds,
      labelId,
      subtasks: Array.isArray(task.subtasks)
        ? task.subtasks.map((st) => ({
            id: st.id || `sub_${Math.random().toString(36).slice(2, 8)}`,
            text: String(st.text || "").trim(),
            done: Boolean(st.done),
            createdAt: st.createdAt || new Date().toISOString(),
            completedAt: st.completedAt || null,
          }))
        : [],
      createdAt: task.createdAt || new Date().toISOString(),
      completedAt: task.completedAt || null,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function removeQuickTaskDoc(uid, taskId) {
  if (!uid || !taskId) return;
  await deleteDoc(doc(db, "users", uid, "quickTasks", taskId));
}

async function clearCollection(uid, refFn) {
  let total = 0;
  for (let pass = 0; pass < 2; pass += 1) {
    const snap = await getDocs(refFn(uid));
    if (snap.empty) return total;
    const docs = snap.docs;
    const CHUNK = 400;
    for (let i = 0; i < docs.length; i += CHUNK) {
      const batch = writeBatch(db);
      docs.slice(i, i + CHUNK).forEach((d) => batch.delete(d.ref));
      await batch.commit();
      total += Math.min(CHUNK, docs.length - i);
    }
  }
  return total;
}

/** Delete every quick task for this user (app reset). Retries once if anything remains. */
export async function clearAllQuickTaskDocs(uid) {
  if (!uid) return 0;
  const total = await clearCollection(uid, quickTasksRef);
  await clearCollection(uid, workspacesRef);
  await clearCollection(uid, labelsRef);
  await clearCollection(uid, (u) => collection(db, "users", u, "tasks"));
  const left = await getDocs(quickTasksRef(uid));
  if (!left.empty) {
    throw new Error("Some quick tasks could not be deleted from Firestore.");
  }
  await ensureDefaultWorkspace(uid);
  return total;
}

export async function fetchQuickTasks(uid) {
  const snap = await getDocs(quickTasksRef(uid));
  return snap.docs.map((d) => normalizeQuickTask(d.id, d.data()));
}

/** Upload local-only items that are missing in the cloud (one-time / first sync). */
export async function migrateLocalQuickTasks(uid, localItems, clearedAt = 0) {
  if (!uid || !localItems?.length) return 0;
  const cut = Number(clearedAt) || 0;
  const eligible = localItems.filter((t) => {
    if (!t?.id) return false;
    if (!cut) return true;
    const created = new Date(t.createdAt || 0).getTime();
    return !Number.isNaN(created) && created > cut;
  });
  if (!eligible.length) return 0;

  const cloud = await fetchQuickTasks(uid);
  const cloudIds = new Set(cloud.map((t) => t.id));
  const missing = eligible.filter((t) => !cloudIds.has(t.id));
  if (!missing.length) return 0;

  const CHUNK = 400;
  for (let i = 0; i < missing.length; i += CHUNK) {
    const batch = writeBatch(db);
    missing.slice(i, i + CHUNK).forEach((task) => {
      batch.set(doc(db, "users", uid, "quickTasks", task.id), {
        title: task.title || "",
        description: task.description || "",
        done: Boolean(task.done),
        dateKey: task.dateKey || "",
        workspaceId: task.workspaceId || DEFAULT_WORKSPACE_ID,
        dueDate: task.dueDate || null,
        labelIds: Array.isArray(task.labelIds)
          ? task.labelIds.filter(Boolean).map((x) => String(x))
          : task.labelId
            ? [String(task.labelId)]
            : [],
        labelId: task.labelId || null,
        subtasks: Array.isArray(task.subtasks) ? task.subtasks : [],
        createdAt: task.createdAt || new Date().toISOString(),
        completedAt: task.completedAt || null,
        updatedAt: serverTimestamp(),
      });
    });
    await batch.commit();
  }
  return missing.length;
}

export async function batchShiftQuickTasksToToday(uid, shiftedTasks = [], removeIds = []) {
  if (!uid) return;

  // Combine operations so delete & set happen atomically per batch chunk, preventing data loss
  const operations = [];
  removeIds.forEach((id) => {
    if (id) operations.push({ type: "delete", id });
  });
  shiftedTasks.forEach((task) => {
    if (task?.id) operations.push({ type: "set", task });
  });

  if (!operations.length) return;

  const CHUNK = 400;
  for (let i = 0; i < operations.length; i += CHUNK) {
    const batch = writeBatch(db);
    operations.slice(i, i + CHUNK).forEach((op) => {
      if (op.type === "delete") {
        batch.delete(doc(db, "users", uid, "quickTasks", op.id));
      } else {
        const task = op.task;
        const labelIds = Array.isArray(task.labelIds)
          ? task.labelIds.filter(Boolean).map((x) => String(x))
          : task.labelId
            ? [String(task.labelId)]
            : [];
        batch.set(
          doc(db, "users", uid, "quickTasks", task.id),
          {
            title: task.title || "",
            done: Boolean(task.done),
            dateKey: task.dateKey || "",
            workspaceId: task.workspaceId || DEFAULT_WORKSPACE_ID,
            dueDate: task.dueDate || null,
            labelIds,
            labelId: task.labelId || labelIds[0] || null,
            subtasks: Array.isArray(task.subtasks) ? task.subtasks : [],
            createdAt: task.createdAt || new Date().toISOString(),
            completedAt: task.completedAt || null,
            updatedAt: serverTimestamp(),
          },
          { merge: true }
        );
      }
    });
    await batch.commit();
  }
}

