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
import { addDaysToKey, daysBetween, formatMonthDay, todayKey, toKey } from "./date";
import {
  calculateStepGrading,
  gradeFromScore,
  isStepMandatory,
  generateFeedback,
  BASE_MANDATORY_SCORE,
  BONUS_EXTRA_MARKS_POOL,
  FAIL_SCORE_CEILING,
} from "./flowGrading.js";

/** Curated color themes for Follow Flow, grouped by mood & tone */
export const FLOW_COLOR_CATEGORIES = [
  {
    id: "warm",
    name: "Warm & Vital",
    colors: [
      { id: "red", value: "#fecaca", ink: "#991b1b", name: "Red" },
      { id: "coral", value: "#ffe0d6", ink: "#b33a2b", name: "Coral" },
      { id: "orange", value: "#fed7aa", ink: "#9a3412", name: "Orange" },
      { id: "amber", value: "#fef3c7", ink: "#b45309", name: "Amber" },
      { id: "yellow", value: "#fff085", ink: "#854d0e", name: "Yellow" },
      { id: "rose", value: "#fecdd3", ink: "#9f1239", name: "Rose" },
    ],
  },
  {
    id: "green",
    name: "Fresh & Green",
    colors: [
      { id: "green", value: "#bbf7d0", ink: "#166534", name: "Green" },
      { id: "lime", value: "#bbf451", ink: "#365314", name: "Lime" },
      { id: "mint", value: "#ccfbf1", ink: "#115e59", name: "Mint" },
      { id: "emerald", value: "#dcfce7", ink: "#15803d", name: "Emerald" },
      { id: "teal", value: "#d2f4ef", ink: "#0f6e65", name: "Teal" },
      { id: "sage", value: "#d1fae5", ink: "#065f46", name: "Sage" },
    ],
  },
  {
    id: "cool",
    name: "Cool & Calm",
    colors: [
      { id: "cyan", value: "#a5f3fc", ink: "#155e75", name: "Cyan" },
      { id: "blue", value: "#bae6fd", ink: "#075985", name: "Blue" },
      { id: "sky", value: "#e0f2fe", ink: "#0369a1", name: "Sky" },
      { id: "ocean", value: "#7dd3fc", ink: "#0369a1", name: "Ocean" },
      { id: "indigo", value: "#c7d2fe", ink: "#3730a3", name: "Indigo" },
      { id: "cobalt", value: "#dbeafe", ink: "#1d4ed8", name: "Cobalt" },
    ],
  },
  {
    id: "berry",
    name: "Berry & Violet",
    colors: [
      { id: "purple", value: "#e9d5ff", ink: "#6b21a8", name: "Purple" },
      { id: "pink", value: "#fbcfe8", ink: "#9d174d", name: "Pink" },
      { id: "lavender", value: "#ede9fe", ink: "#6d28d9", name: "Lavender" },
      { id: "fuchsia", value: "#fae8ff", ink: "#a21caf", name: "Fuchsia" },
      { id: "plum", value: "#f5d0fe", ink: "#86198f", name: "Plum" },
      { id: "lilac", value: "#ddd6fe", ink: "#5b21b6", name: "Lilac" },
    ],
  },
  {
    id: "earth",
    name: "Earth & Minimal",
    colors: [
      { id: "brown", value: "#e8d5c4", ink: "#6e3d1b", name: "Brown" },
      { id: "sand", value: "#f5ebe0", ink: "#5c4033", name: "Sand" },
      { id: "clay", value: "#fae1dd", ink: "#7f4f46", name: "Clay" },
      { id: "slate", value: "#e2e8f0", ink: "#334155", name: "Slate" },
      { id: "taupe", value: "#e7e5e4", ink: "#44403c", name: "Taupe" },
    ],
  },
];

export const FLOW_COLORS = FLOW_COLOR_CATEGORIES.flatMap((cat) =>
  cat.colors.map((c) => ({ ...c, category: cat.id, categoryName: cat.name }))
);

const LEGACY_COLOR_MAP = {
  mint: "green",
  sky: "blue",
  peach: "orange",
  lilac: "purple",
  sand: "brown",
  seafoam: "cyan",
  blush: "pink",
  butter: "yellow",
  fog: "indigo",
  sage: "lime",
};

export function flowColorValue(color) {
  if (!color) return FLOW_COLORS[0].value;
  const mapped = LEGACY_COLOR_MAP[color] || color;
  const hit = FLOW_COLORS.find((c) => c.id === mapped || c.value === mapped);
  return hit?.value || color;
}

export function flowColorInk(color) {
  if (!color) return FLOW_COLORS[0].ink;
  const mapped = LEGACY_COLOR_MAP[color] || color;
  const hit = FLOW_COLORS.find((c) => c.id === mapped || c.value === mapped);
  return hit?.ink || "#4a4038";
}

function flowsRef(uid) {
  return collection(db, "users", uid, "followFlows");
}

function isValidDateKey(value) {
  return typeof value === "string" && /^\d{4}-\d{2}-\d{2}$/.test(value);
}

export const DEFAULT_FLOW_CATEGORY_ID = "main";

export function nextFlowCategoryColor(categories = []) {
  const used = new Set(
    (categories || [])
      .map((c) => FLOW_COLORS.find((x) => x.id === c.color || x.value === c.color)?.id)
      .filter(Boolean)
  );
  const free = FLOW_COLORS.find((c) => !used.has(c.id));
  return (free || FLOW_COLORS[categories.length % FLOW_COLORS.length]).id;
}

export function is1HrWorkFlowName(name) {
  if (!name || typeof name !== "string") return false;
  const n = name.trim().toLowerCase();
  return (
    n === "1 hr work task" ||
    n === "1 hr work" ||
    n === "1 hour work task" ||
    n === "1 hour work" ||
    n === "1hr work task" ||
    n === "1hr work" ||
    n.includes("1 hr work") ||
    n.includes("1 hour work") ||
    n.includes("1hr work") ||
    n.startsWith("1 hr") ||
    n.startsWith("1 hour") ||
    n.startsWith("1hr")
  );
}

export function is1HrWorkFlow(flow) {
  if (!flow) return false;
  if (flow.is1HrWork === true) return true;
  return is1HrWorkFlowName(flow.name);
}

export function is1HrWorkCategoryName(name) {
  return is1HrWorkFlowName(name);
}

export function is1HrWorkCategory(cat, flow = null) {
  return is1HrWorkFlow(flow);
}

/**
 * Deduplicates multiple 1-Hour Work flows (e.g. "1 Hr Work" and "1 Hr Work Task")
 * into a single unified flow. Preserves all steps, taskBank suggestions, and reports.
 * Calls onPruneDup(dupId) for each removed duplicate flow to sync deletion with Firestore.
 */
export function pruneDuplicate1HrFlows(flows, onPruneDup = null) {
  if (!Array.isArray(flows)) return [];
  const oneHrFlows = flows.filter((f) => is1HrWorkFlow(f));
  if (oneHrFlows.length <= 1) return flows;

  // We have 2 or more 1-hr flows! Pick primary flow
  const sorted = [...oneHrFlows].sort((a, b) => {
    const aSteps = Array.isArray(a.steps) ? a.steps.length : 0;
    const bSteps = Array.isArray(b.steps) ? b.steps.length : 0;
    if (aSteps !== bSteps) return bSteps - aSteps;

    const aExact = a.name?.trim().toLowerCase() === "1 hr work";
    const bExact = b.name?.trim().toLowerCase() === "1 hr work";
    if (aExact && !bExact) return -1;
    if (!aExact && bExact) return 1;

    const aReports = Array.isArray(a.reports) ? a.reports.length : 0;
    const bReports = Array.isArray(b.reports) ? b.reports.length : 0;
    if (aReports !== bReports) return bReports - aReports;

    const aBank = Array.isArray(a.taskBank) ? a.taskBank.length : 0;
    const bBank = Array.isArray(b.taskBank) ? b.taskBank.length : 0;
    if (aBank !== bBank) return bBank - aBank;

    return (a.createdAt || "") < (b.createdAt || "") ? -1 : 1;
  });

  const primary = { ...sorted[0] };
  const duplicates = sorted.slice(1);

  const existingStepTitles = new Set(
    (primary.steps || []).map((s) => (typeof s === "string" ? s : s?.title || "").trim().toLowerCase())
  );
  const mergedSteps = [...(primary.steps || [])];

  const mergedBank = new Set(
    (Array.isArray(primary.taskBank) ? primary.taskBank : [])
      .map((t) => (typeof t === "string" ? t.trim() : t?.title?.trim()))
      .filter(Boolean)
  );

  const mergedReports = [...(primary.reports || [])];

  duplicates.forEach((dup) => {
    (dup.steps || []).forEach((s) => {
      const title = (typeof s === "string" ? s : s?.title || "").trim();
      if (title && !existingStepTitles.has(title.toLowerCase())) {
        mergedSteps.push(s);
        existingStepTitles.add(title.toLowerCase());
      }
      if (title) mergedBank.add(title);
    });

    (Array.isArray(dup.taskBank) ? dup.taskBank : []).forEach((t) => {
      const val = typeof t === "string" ? t.trim() : t?.title?.trim();
      if (val) mergedBank.add(val);
    });

    (dup.reports || []).forEach((r) => {
      if (r?.dateKey && !mergedReports.some((mr) => mr.dateKey === r.dateKey)) {
        mergedReports.push(r);
      }
    });

    if (typeof onPruneDup === "function" && dup.id) {
      try {
        onPruneDup(dup.id);
      } catch (err) {
        console.warn("Failed to prune duplicate 1-hr flow:", err);
      }
    }
  });

  primary.name = "1 Hr Work";
  primary.is1HrWork = true;
  primary.repeat = "daily";
  primary.anyOrder = true;
  primary.steps = mergedSteps;
  primary.taskBank = Array.from(mergedBank);
  primary.reports = mergedReports.slice(0, 31);

  const dupIdSet = new Set(duplicates.map((d) => d.id));
  return flows
    .filter((f) => !dupIdSet.has(f.id))
    .map((f) => (f.id === primary.id ? primary : f));
}

export function normalizeFlowCategory(data = {}, index = 0) {
  const name = (data.name || (index === 0 ? "Main" : `Category ${index + 1}`)).trim().slice(0, 32);
  const hit = FLOW_COLORS.find((c) => c.id === data.color || c.value === data.color);
  return {
    id: data.id || (index === 0 ? DEFAULT_FLOW_CATEGORY_ID : `cat-${index}`),
    name: name || "Category",
    color: hit?.id || FLOW_COLORS[index % FLOW_COLORS.length].id,
    is1HrWork: false,
  };
}

export function flowCategories(flow) {
  const is1Hr = is1HrWorkFlow(flow);
  let raw = Array.isArray(flow?.categories) ? flow.categories : [];
  if (!is1Hr && raw.length > 1) {
    // If this is a regular everyday flow (e.g. Daily Fix Habits), remove any accidental empty "1 Hr Work" tab
    const steps = Array.isArray(flow?.steps) ? flow.steps : [];
    raw = raw.filter((c) => {
      if (is1HrWorkFlowName(c?.name)) {
        const hasSteps = steps.some((s) => (s.categoryId || DEFAULT_FLOW_CATEGORY_ID) === c.id);
        return hasSteps;
      }
      return true;
    });
  }
  if (raw.length > 0) return raw.map((c, i) => normalizeFlowCategory(c, i));
  return [normalizeFlowCategory({ id: DEFAULT_FLOW_CATEGORY_ID, name: "Main", color: "sky" }, 0)];
}

export function stepCategoryId(step, flow) {
  const cats = flowCategories(flow);
  const id = step?.categoryId || null;
  if (id && cats.some((c) => c.id === id)) return id;
  return cats[0]?.id || DEFAULT_FLOW_CATEGORY_ID;
}

export const WEEKDAY_OPTIONS = [
  { id: 1, short: "Mon", full: "Monday" },
  { id: 2, short: "Tue", full: "Tuesday" },
  { id: 3, short: "Wed", full: "Wednesday" },
  { id: 4, short: "Thu", full: "Thursday" },
  { id: 5, short: "Fri", full: "Friday" },
  { id: 6, short: "Sat", full: "Saturday" },
  { id: 0, short: "Sun", full: "Sunday" },
];

export function normalizeDaysOfWeek(val) {
  if (!val) return null;
  const arr = Array.isArray(val) ? val : [];
  const cleaned = Array.from(
    new Set(
      arr
        .map(Number)
        .filter((n) => Number.isInteger(n) && n >= 0 && n <= 6)
    )
  ).sort((a, b) => {
    // Sort Mon (1) to Sun (0)
    const orderA = a === 0 ? 7 : a;
    const orderB = b === 0 ? 7 : b;
    return orderA - orderB;
  });
  return cleaned.length > 0 ? cleaned : null;
}

export function formatDaysOfWeekLabel(daysOfWeek) {
  const days = normalizeDaysOfWeek(daysOfWeek);
  if (!days || days.length === 0) return "Daily";
  if (days.length === 7) return "Daily (Every day)";

  const isWeekdays = days.length === 5 && [1, 2, 3, 4, 5].every((d) => days.includes(d));
  if (isWeekdays) return "Weekdays (Mon–Fri)";

  const isWeekends = days.length === 2 && [0, 6].every((d) => days.includes(d));
  if (isWeekends) return "Weekends (Sat–Sun)";

  const dayMap = { 1: "Mon", 2: "Tue", 3: "Wed", 4: "Thu", 5: "Fri", 6: "Sat", 0: "Sun" };
  return days.map((d) => dayMap[d]).join(", ");
}

export function normalizeFlowStep(data = {}, index = 0) {
  const gap = Number(data.gapDays);
  return {
    id: data.id || `step-${index}`,
    title: (data.title || "").trim() || `Step ${index + 1}`,
    done: Boolean(data.done),
    completedAt: data.completedAt || null,
    startDate: isValidDateKey(data.startDate) ? data.startDate : null,
    endDate: isValidDateKey(data.endDate) ? data.endDate : null,
    gapDays: Number.isFinite(gap) && gap > 0 ? Math.min(30, Math.max(0, Math.round(gap))) : null,
    daysOfWeek: normalizeDaysOfWeek(data.daysOfWeek),
    categoryId: data.categoryId || DEFAULT_FLOW_CATEGORY_ID,
    dateKey: isValidDateKey(data.dateKey) ? data.dateKey : null,
    carriedFrom: isValidDateKey(data.carriedFrom) ? data.carriedFrom : null,
    createdAt: typeof data.createdAt === "string" && data.createdAt ? data.createdAt : null,
    isMandatory: Boolean(data.isMandatory || data.mandatory || data.starred),
  };
}

export function normalizeFollowFlow(id, data = {}) {
  const steps = Array.isArray(data.steps)
    ? data.steps.map((s, i) => normalizeFlowStep(s, i))
    : [];
  const reports = Array.isArray(data.reports)
    ? data.reports
        .map((r) => ({
          dateKey: r.dateKey || "",
          pct: Number(r.pct) || 0,
          grade: r.grade || gradeFromPct(Number(r.pct) || 0),
          feedback: r.feedback || feedbackForGrade(r.grade || gradeFromPct(Number(r.pct) || 0)),
          done: Number(r.done) || 0,
          total: Number(r.total) || 0,
          categories: Array.isArray(r.categories)
            ? r.categories.map((c) => ({
                id: c.id || "",
                name: (c.name || "Category").slice(0, 32),
                color: c.color || "",
                done: Number(c.done) || 0,
                total: Number(c.total) || 0,
                pct: Number(c.pct) || 0,
                grade: c.grade || gradeFromPct(Number(c.pct) || 0),
              })).filter((c) => c.id)
            : [],
        }))
        .filter((r) => r.dateKey)
        .slice(0, 31)
    : [];
  const repeat = data.repeat === "daily" ? "daily" : null;
  const labelIds = Array.isArray(data.labelIds)
    ? data.labelIds.filter(Boolean).map((x) => String(x).trim()).filter(Boolean)
    : data.labelId
      ? [String(data.labelId).trim()].filter(Boolean)
      : [];
  const startDate =
    typeof data.startDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(data.startDate)
      ? data.startDate
      : null;
  const endDate =
    repeat === "daily" && typeof data.endDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(data.endDate)
      ? data.endDate
      : null;
  const categories = flowCategories({ categories: data.categories });
  const anyOrder = repeat === "daily" && Boolean(data.anyOrder);
  const is1HrWork = Boolean(data.is1HrWork || is1HrWorkFlowName(data.name));
  const taskBank = Array.isArray(data.taskBank)
    ? Array.from(
        new Set(
          data.taskBank
            .map((t) => (typeof t === "string" ? t : t?.title || "").trim())
            .filter(Boolean)
        )
      ).slice(0, 150)
    : [];
  return {
    id,
    name: (data.name || "Flow").trim() || "Flow",
    color: flowColorValue(data.color),
    steps: steps.map((s) => ({
      ...s,
      categoryId: categories.some((c) => c.id === s.categoryId)
        ? s.categoryId
        : categories[0].id,
    })),
    categories,
    anyOrder,
    repeat,
    is1HrWork,
    taskBank,
    dayKey: data.dayKey || null,
    startDate,
    endDate,
    labelIds,
    reports,
    achievements: Array.isArray(data.achievements)
      ? data.achievements
          .filter((a) => a?.id)
          .map((a) => ({ id: String(a.id), unlockedAt: a.unlockedAt || null }))
          .slice(0, 50)
      : [],
    createdAt: data.createdAt || new Date().toISOString(),
  };
}

/** Everyday still running on this calendar day (inclusive of flow endDate). */
export function isEverydayActive(flow, day = null) {
  if (!flow || flow.repeat !== "daily") return false;
  const d = day || todayKey();
  if (flow.startDate && isValidDateKey(flow.startDate) && flow.startDate > d) return false;
  if (flow.endDate && isValidDateKey(flow.endDate) && flow.endDate < d) return false;
  return true;
}

/** Returns friendly label for repeat interval / gap / weekdays. */
export function getStepCadenceLabel(gapDaysOrStep, maybeDaysOfWeek = null) {
  let gapDays = null;
  let daysOfWeek = null;

  if (gapDaysOrStep && typeof gapDaysOrStep === "object") {
    gapDays = gapDaysOrStep.gapDays;
    daysOfWeek = gapDaysOrStep.daysOfWeek;
  } else {
    gapDays = gapDaysOrStep;
    daysOfWeek = maybeDaysOfWeek;
  }

  const cleanedDays = normalizeDaysOfWeek(daysOfWeek);
  if (cleanedDays && cleanedDays.length > 0) {
    return formatDaysOfWeekLabel(cleanedDays);
  }

  const g = Number(gapDays) || 0;
  if (g <= 0) return "Daily (Every day)";
  if (g === 1) return "Alternate (1 day gap)";
  if (g === 2) return "Every 3 days (2 days gap)";
  if (g === 3) return "Every 4 days (3 days gap)";
  if (g === 4) return "Every 5 days (4 days gap)";
  if (g === 6) return "Weekly (6 days gap)";
  return `Every ${g + 1} days (${g}d gap)`;
}

/** Returns a compact badge label for step chips (e.g. "Alternate", "3d gap", "Mon–Fri", "Mon, Tue"). */
export function getStepCadenceShortBadge(step) {
  if (!step) return "Daily";
  const cleanedDays = normalizeDaysOfWeek(step.daysOfWeek);
  if (cleanedDays && cleanedDays.length > 0) {
    if (cleanedDays.length === 7) return "Every day";
    const isWeekdays = cleanedDays.length === 5 && [1, 2, 3, 4, 5].every((d) => cleanedDays.includes(d));
    if (isWeekdays) return "Mon–Fri";
    const isWeekends = cleanedDays.length === 2 && [0, 6].every((d) => cleanedDays.includes(d));
    if (isWeekends) return "Sat–Sun";
    const dayMap = { 1: "Mon", 2: "Tue", 3: "Wed", 4: "Thu", 5: "Fri", 6: "Sat", 0: "Sun" };
    if (cleanedDays.length <= 3) {
      return cleanedDays.map((d) => dayMap[d]).join(", ");
    }
    return `${cleanedDays.length}d/wk`;
  }
  const g = Number(step.gapDays) || 0;
  if (g <= 0) return "Daily";
  if (g === 1) return "Alternate";
  return `${g}d gap`;
}

/** Step counts for this day: optional startDate ≤ day ≤ optional endDate and satisfies optional daysOfWeek or gapDays. */
export function isFlowStepActiveOnDay(step, day = null) {
  const d = day || todayKey();
  if (step?.startDate && isValidDateKey(step.startDate) && step.startDate > d) return false;
  if (step?.endDate && isValidDateKey(step.endDate) && step.endDate < d) return false;

  const daysOfWeek = normalizeDaysOfWeek(step?.daysOfWeek);
  if (daysOfWeek && daysOfWeek.length > 0) {
    const parts = d.split("-").map(Number);
    if (parts.length === 3 && !parts.some(isNaN)) {
      const dow = new Date(parts[0], parts[1] - 1, parts[2]).getDay();
      if (!daysOfWeek.includes(dow)) {
        return false;
      }
    }
    return true;
  }

  const gap = Number(step?.gapDays) || 0;
  if (gap > 0) {
    const anchor = step?.startDate && isValidDateKey(step.startDate)
      ? step.startDate
      : step?.dateKey && isValidDateKey(step.dateKey)
        ? step.dateKey
        : null;
    if (anchor) {
      if (d < anchor) return false;
      const interval = gap + 1;
      const diff = daysBetween(anchor, d);
      if (diff % interval !== 0) {
        return false;
      }
    }
  }

  return true;
}

/** Returns the next dateKey when this step will be active (up to 60 days ahead). */
export function getStepNextActiveDay(step, day = null, strictlyAfter = false) {
  const d = day || todayKey();
  const start = step?.startDate && isValidDateKey(step.startDate) ? step.startDate : null;
  const end = step?.endDate && isValidDateKey(step.endDate) ? step.endDate : null;

  if (end && end < d) return null;

  const baseDate = start && start > d ? start : d;
  const startOffset = strictlyAfter ? 1 : (baseDate === d && isFlowStepActiveOnDay(step, d) ? 1 : 0);

  for (let offset = startOffset; offset <= 60; offset++) {
    const targetKey = addDaysToKey(baseDate, offset);
    if (end && targetKey > end) return null;
    if (isFlowStepActiveOnDay(step, targetKey)) {
      return targetKey;
    }
  }
  return null;
}

/** Steps that belong in today’s Everyday sequence (all steps for one-shot flows). */
export function activeFlowSteps(flow, day = null) {
  const steps = flow?.steps || [];
  if (flow?.repeat !== "daily") return steps;
  const d = day || flow.dayKey || todayKey();
  if (is1HrWorkFlow(flow)) {
    return steps.filter((s) => s.dateKey === d || !s.dateKey || !s.done);
  }
  return steps.filter((s) => isFlowStepActiveOnDay(s, d));
}

function createdLocalDateKey(step) {
  if (!step?.createdAt) return null;
  const d = new Date(step.createdAt);
  if (Number.isNaN(d.getTime())) return null;
  const key = toKey(d);
  return isValidDateKey(key) ? key : null;
}

/** Resolve original dateKey if an unfinished 1-Hr task carried past midnight, or null. */
export function getStepCarriedDate(step, today = null, pausedEntry = null) {
  if (!step || step.done) return null;
  const d = today || todayKey();
  const explicit = isValidDateKey(step.carriedFrom) && step.carriedFrom < d ? step.carriedFrom : null;
  const staleStepDate = isValidDateKey(step.dateKey) && step.dateKey < d ? step.dateKey : null;
  const staleCreated = createdLocalDateKey(step);
  const createdPast = staleCreated && staleCreated < d ? staleCreated : null;
  const pausedPast = isValidDateKey(pausedEntry?.pausedDateKey) && pausedEntry.pausedDateKey < d
    ? pausedEntry.pausedDateKey
    : null;
  return explicit || staleStepDate || createdPast || pausedPast || null;
}

/** Friendly badge when an unfinished 1-Hr task carried past midnight. */
export function formatCarriedFromLabel(step, today = null, pausedEntry = null) {
  const d = today || todayKey();
  const carried = getStepCarriedDate(step, d, pausedEntry);
  if (!carried) return null;
  const yesterday = addDaysToKey(d, -1);
  if (carried === yesterday) return "Shifted · Yesterday";
  const md = formatMonthDay(carried);
  return `Shifted · ${md.month} ${md.day}`;
}

/** Detailed short phrase for step subtitle (e.g. "Yesterday (Dec 1)" or "Nov 30"). */
export function formatCarriedFromSubtext(step, today = null, pausedEntry = null) {
  const d = today || todayKey();
  const carried = getStepCarriedDate(step, d, pausedEntry);
  if (!carried) return null;
  const yesterday = addDaysToKey(d, -1);
  const md = formatMonthDay(carried);
  if (carried === yesterday) return `Yesterday (${md.month} ${md.day})`;
  return `${md.month} ${md.day}`;
}

export function flowProgress(flow, day = null) {
  const d =
    day ||
    (flow?.repeat === "daily" ? flow.dayKey || todayKey() : null) ||
    todayKey();
  const steps = activeFlowSteps(flow, d);
  const grading = calculateStepGrading(steps);
  const activeIndex = steps.findIndex((s) => !s.done);
  return {
    total: grading.total,
    done: grading.done,
    pct: grading.pct,
    grade: grading.grade,
    grading,
    activeIndex: activeIndex === -1 ? (grading.total === 0 ? -1 : grading.total) : activeIndex,
    complete: grading.complete,
  };
}

export function flowProgressInCategory(flow, categoryId, day = null) {
  const d =
    day ||
    (flow?.repeat === "daily" ? flow.dayKey || todayKey() : null) ||
    todayKey();
  const steps = activeFlowSteps(flow, d).filter(
    (s) => stepCategoryId(s, flow) === categoryId
  );
  const grading = calculateStepGrading(steps);
  return {
    total: grading.total,
    done: grading.done,
    pct: grading.pct,
    grade: grading.grade,
    grading,
    complete: grading.complete,
  };
}

function categoryReportSlice(flow, dateKey) {
  return flowCategories(flow)
    .map((c) => {
      const p = flowProgressInCategory(flow, c.id, dateKey);
      if (p.total === 0) return null;
      const g = p.grading || {};
      return {
        id: c.id,
        name: c.name,
        color: c.color,
        done: p.done,
        total: p.total,
        pct: p.pct,
        grade: p.grade,
        feedback: g.feedback || feedbackForGrade(p.grade),
        hasMandatory: Boolean(g.hasMandatory),
        mandatoryFailed: Boolean(g.mandatoryFailed),
        mandatoryTotal: Number(g.mandatoryTotal) || 0,
        mandatoryDone: Number(g.mandatoryDone) || 0,
        mandatoryMissed: Number(g.mandatoryMissed) || 0,
        optionalTotal: Number(g.optionalTotal) || 0,
        optionalDone: Number(g.optionalDone) || 0,
        extraMarksEarned: Number(g.extraMarksEarned) || 0,
        baseMarksEarned: Number(g.baseMarksEarned) || 0,
      };
    })
    .filter(Boolean);
}

export const REPORT_PERIODS = [
  { id: "week", days: 7, label: "7 days" },
  { id: "fortnight", days: 14, label: "2 weeks" },
  { id: "month", days: 30, label: "1 month" },
];

function normalizeStoredCategoryReport(c = {}) {
  const pct = Number(c.pct) || 0;
  return {
    id: c.id || "",
    name: (c.name || "Category").slice(0, 32),
    color: c.color || "",
    done: Number(c.done) || 0,
    total: Number(c.total) || 0,
    pct,
    grade: c.grade || gradeFromPct(pct),
    feedback: c.feedback || "",
    hasMandatory: Boolean(c.hasMandatory),
    mandatoryFailed: Boolean(c.mandatoryFailed),
    mandatoryTotal: Number(c.mandatoryTotal) || 0,
    mandatoryDone: Number(c.mandatoryDone) || 0,
    mandatoryMissed: Number(c.mandatoryMissed) || 0,
    optionalTotal: Number(c.optionalTotal) || 0,
    optionalDone: Number(c.optionalDone) || 0,
    extraMarksEarned: Number(c.extraMarksEarned) || 0,
    baseMarksEarned: Number(c.baseMarksEarned) || 0,
  };
}

export function snapshotForDay(flow, dateKey) {
  if (!flow || !dateKey) return null;
  if (dateKey === todayKey()) return buildEverydayReport(flow, dateKey);
  const hit = (flow.reports || []).find((r) => r.dateKey === dateKey);
  if (!hit) return null;
  return {
    ...hit,
    categories: Array.isArray(hit.categories)
      ? hit.categories.map(normalizeStoredCategoryReport).filter((c) => c.id && c.total > 0)
      : [],
  };
}

function keysInWindow(endKey, days) {
  const list = [];
  for (let i = days - 1; i >= 0; i -= 1) {
    list.push(addDaysToKey(endKey, -i));
  }
  return list;
}

function sumSnapshots(snaps) {
  const done = snaps.reduce((n, r) => n + (Number(r.done) || 0), 0);
  const total = snaps.reduce((n, r) => n + (Number(r.total) || 0), 0);
  const pct = total === 0 ? 0 : Math.round((done / total) * 100);
  const grade = gradeFromPct(pct);
  return { done, total, pct, grade, feedback: feedbackForGrade(grade) };
}

/** Average completion across the last `days` calendar days (includes today if in range). */
export function periodReportForFlow(flow, days, endKey = todayKey()) {
  if (!flow || flow.repeat !== "daily") return null;
  const created = flow.createdAt ? String(flow.createdAt).slice(0, 10) : null;
  const snaps = keysInWindow(endKey, days)
    .filter((k) => !created || k >= created)
    .filter((k) => !flow.endDate || k <= flow.endDate)
    .map((k) => snapshotForDay(flow, k))
    .filter(Boolean);
  if (!snaps.length) return null;
  const sum = sumSnapshots(snaps);
  return {
    dateKey: endKey,
    periodDays: days,
    daysLogged: snaps.length,
    ...sum,
  };
}

export function periodReportsForCategories(flow, days, endKey = todayKey()) {
  if (!flow || flow.repeat !== "daily") return [];
  const created = flow.createdAt ? String(flow.createdAt).slice(0, 10) : null;
  const keys = keysInWindow(endKey, days)
    .filter((k) => !created || k >= created)
    .filter((k) => !flow.endDate || k <= flow.endDate);
  const cats = flowCategories(flow);
  return cats
    .map((cat) => {
      const snaps = keys
        .map((k) => {
          const day = snapshotForDay(flow, k);
          if (!day) return null;
          const row = (day.categories || []).find((c) => c.id === cat.id);
          return row && row.total > 0 ? row : null;
        })
        .filter(Boolean);
      if (!snaps.length) return null;
      const sum = sumSnapshots(snaps);
      return {
        category: cat,
        report: {
          dateKey: endKey,
          periodDays: days,
          daysLogged: snaps.length,
          ...sum,
        },
      };
    })
    .filter(Boolean);
}

/** School-style grades from completion percent. */
export function gradeFromPct(pct) {
  return gradeFromScore(pct);
}

export function feedbackForGrade(grade) {
  switch (grade) {
    case "A+":
      return "Outstanding day — you finished every step.";
    case "A":
      return "Excellent work — almost a perfect day.";
    case "B+":
      return "Strong day — this rhythm is solid.";
    case "B":
      return "Good progress — a little more and you’re golden.";
    case "C+":
      return "Decent effort — keep pushing the sequence.";
    case "C":
      return "Halfway there — tomorrow can climb.";
    case "D+":
      return "A start — lock in a few more steps next time.";
    case "D":
      return "Light day — show up again tomorrow.";
    case "E":
      return "Barely scratched it — reset and try again.";
    default:
      return "Missed day — fresh slate starts now.";
  }
}

export function buildEverydayReport(flow, dateKey) {
  const prog = flowProgress(flow, dateKey);
  const grading = prog.grading || calculateStepGrading(activeFlowSteps(flow, dateKey));
  return {
    dateKey,
    pct: grading.pct,
    grade: grading.grade,
    feedback: grading.feedback || feedbackForGrade(grading.grade),
    done: grading.done,
    total: grading.total,
    hasMandatory: grading.hasMandatory,
    mandatoryFailed: grading.mandatoryFailed,
    mandatoryTotal: grading.mandatoryTotal,
    mandatoryDone: grading.mandatoryDone,
    mandatoryMissed: grading.mandatoryMissed,
    optionalTotal: grading.optionalTotal,
    optionalDone: grading.optionalDone,
    extraMarksEarned: grading.extraMarksEarned,
    baseMarksEarned: grading.baseMarksEarned,
    categories: categoryReportSlice(flow, dateKey),
  };
}

export {
  calculateStepGrading,
  calculateFlowGrading,
  calculateCategoryGrading,
  gradeFromScore,
  isStepMandatory,
  generateFeedback,
  BASE_MANDATORY_SCORE,
  BONUS_EXTRA_MARKS_POOL,
  FAIL_SCORE_CEILING,
} from "./flowGrading.js";

export function get1HrTaskSuggestions(flow) {
  if (!flow) return [];
  const set = new Set();
  if (Array.isArray(flow.taskBank)) {
    flow.taskBank.forEach((t) => {
      const val = typeof t === "string" ? t : t?.title;
      if (typeof val === "string" && val.trim()) set.add(val.trim());
    });
  }
  if (Array.isArray(flow.reports)) {
    flow.reports.forEach((r) => {
      if (Array.isArray(r?.stepTitles)) {
        r.stepTitles.forEach((t) => {
          const val = typeof t === "string" ? t : t?.title;
          if (typeof val === "string" && val.trim()) set.add(val.trim());
        });
      }
    });
  }
  if (Array.isArray(flow.steps)) {
    flow.steps.forEach((s) => {
      if (typeof s?.title === "string" && s.title.trim()) set.add(s.title.trim());
    });
  }
  return Array.from(set);
}

/** If an Everyday flow’s dayKey is before today, archive a report and reset steps. */
export function rollEverydayFlow(flow, today = null) {
  if (!flow || flow.repeat !== "daily") return { flow, changed: false, report: null };
  const day = today || todayKey();
  const dayKey = flow.dayKey;
  const is1Hr = is1HrWorkFlow(flow);

  // 1-Hour Work flow: archive completed steps, carry forward open tasks, keep bank updated
  if (is1Hr) {
    const dateChanged = Boolean(dayKey && dayKey < day);
    const hasUntaggedSteps = (flow.steps || []).some((s) => !s.dateKey);
    const hasPastSteps = (flow.steps || []).some((s) => isValidDateKey(s.dateKey) && s.dateKey < day);

    // If date changed or dayKey is not today or any steps need rollover
    if (dateChanged || flow.dayKey !== day || hasUntaggedSteps || hasPastSteps) {
      const taskBank = new Set(Array.isArray(flow.taskBank) ? flow.taskBank : []);
      // Preserve ALL step titles in taskBank suggestions pool
      (flow.steps || []).forEach((s) => {
        const title = typeof s === "string" ? s : s?.title;
        if (typeof title === "string" && title.trim()) {
          taskBank.add(title.trim());
        }
      });

      // If date changed, archive yesterday's report
      const shouldReport = dateChanged && (!flow.endDate || dayKey <= flow.endDate);
      const report = shouldReport ? buildEverydayReport(flow, dayKey) : null;
      const reports = report
        ? [report, ...(flow.reports || [])]
            .filter((r, i, arr) => r.dateKey && arr.findIndex((x) => x.dateKey === r.dateKey) === i)
            .slice(0, 31)
        : flow.reports || [];

      // Keep:
      // 1. Steps explicitly created today
      // 2. Open / incomplete steps from previous days (carried forward to today so work is never lost!)
      // 3. Steps without dateKey (assigned to today)
      const rolledSteps = (flow.steps || [])
        .filter((s) => s.dateKey === day || !s.dateKey || !s.done)
        .map((s) => {
          const createdPast = createdLocalDateKey(s);
          const pastDate = isValidDateKey(s.dateKey) && s.dateKey < day
            ? s.dateKey
            : (dateChanged ? dayKey : (createdPast && createdPast < day ? createdPast : null));
          const nextCarriedFrom = !s.done && pastDate
            ? (s.carriedFrom || pastDate)
            : (s.carriedFrom || null);
          return {
            ...s,
            dateKey: day,
            carriedFrom: nextCarriedFrom,
          };
        });

      return {
        flow: {
          ...flow,
          steps: rolledSteps,
          taskBank: Array.from(taskBank),
          dayKey: day,
          reports,
        },
        changed: true,
        report,
      };
    }
    return { flow, changed: false, report: null };
  }

  // Standard everyday flows (routines / habits)
  if (dayKey && dayKey >= day) {
    return { flow, changed: false, report: null };
  }

  const shouldReport = !flow.endDate || (dayKey && dayKey <= flow.endDate);
  const report = shouldReport && dayKey ? buildEverydayReport(flow, dayKey) : null;
  const reports = report
    ? [report, ...(flow.reports || [])]
        .filter((r, i, arr) => r.dateKey && arr.findIndex((x) => x.dateKey === r.dateKey) === i)
        .slice(0, 31)
    : flow.reports || [];
  const stillActive = isEverydayActive(flow, day);

  const resetSteps = stillActive
    ? (flow.steps || []).map((s) => ({
        ...s,
        done: false,
        completedAt: null,
      }))
    : flow.steps || [];

  return {
    flow: { ...flow, steps: resetSteps, dayKey: day, reports },
    changed: true,
    report,
  };
}

/**
 * After ticking any step in any-order mode, done items bubble to the top
 * of their category in the order they were completed.
 */
export function reorderAnyOrderInCategory(flow, categoryId) {
  const steps = [...(flow?.steps || [])];
  const cid = categoryId || flowCategories(flow)[0]?.id;
  const indexes = [];
  const cat = [];
  steps.forEach((s, i) => {
    if (stepCategoryId(s, flow) === cid) {
      indexes.push(i);
      cat.push(s);
    }
  });
  const done = cat
    .filter((s) => s.done)
    .sort((a, b) => {
      const ta = a.completedAt || "";
      const tb = b.completedAt || "";
      if (ta === tb) return 0;
      return ta < tb ? -1 : 1;
    });
  const open = cat.filter((s) => !s.done);
  const nextCat = [...done, ...open];
  const out = [...steps];
  indexes.forEach((idx, j) => {
    out[idx] = nextCat[j];
  });
  return out;
}

/**
 * Step is actionable when all earlier same-category steps are done.
 * Everyday any-order mode unlocks every step that is active today.
 */
export function isFlowStepUnlocked(steps, index, day = null, everyday = false, opts = {}) {
  if (index < 0 || index >= (steps?.length || 0)) return false;
  const d = day || todayKey();
  const step = steps[index];
  if (everyday && !isFlowStepActiveOnDay(step, d)) return false;
  if (opts.anyOrder) return true;
  const cid = opts.categoryId || step?.categoryId || DEFAULT_FLOW_CATEGORY_ID;
  for (let i = 0; i < index; i += 1) {
    const prev = steps[i];
    const prevCid = prev?.categoryId || DEFAULT_FLOW_CATEGORY_ID;
    if (prevCid !== cid) continue;
    if (everyday && !isFlowStepActiveOnDay(prev, d)) continue;
    if (!prev?.done) return false;
  }
  return true;
}

export function listenFollowFlows(uid, cb, onError) {
  return onSnapshot(
    flowsRef(uid),
    (snap) => {
      const items = snap.docs
        .map((d) => normalizeFollowFlow(d.id, d.data()))
        .sort((a, b) => new Date(b?.createdAt || 0).getTime() - new Date(a?.createdAt || 0).getTime());
      cb(items);
    },
    (error) => onError?.(error)
  );
}

export async function upsertFollowFlow(uid, flow) {
  if (!uid || !flow?.id) return;
  await setDoc(
    doc(db, "users", uid, "followFlows", flow.id),
    {
      name: flow.name || "Flow",
      color: flowColorValue(flow.color),
      steps: (flow.steps || []).map((s, i) => {
        const gap = Number(s.gapDays);
        return {
          id: s.id || `step-${i}`,
          title: s.title || `Step ${i + 1}`,
          done: Boolean(s.done),
          completedAt: s.completedAt || null,
          startDate: isValidDateKey(s.startDate) ? s.startDate : null,
          endDate: isValidDateKey(s.endDate) ? s.endDate : null,
          gapDays: Number.isFinite(gap) && gap > 0 ? Math.min(30, Math.max(0, Math.round(gap))) : null,
          daysOfWeek: normalizeDaysOfWeek(s.daysOfWeek),
          categoryId: s.categoryId || DEFAULT_FLOW_CATEGORY_ID,
          dateKey: isValidDateKey(s.dateKey) ? s.dateKey : (is1HrWorkFlow(flow) ? todayKey() : null),
          carriedFrom: isValidDateKey(s.carriedFrom) ? s.carriedFrom : null,
          createdAt: typeof s.createdAt === "string" && s.createdAt ? s.createdAt : null,
          isMandatory: Boolean(s.isMandatory || s.mandatory || s.starred),
        };
      }),
      categories: flowCategories(flow).map((c, i) => ({
        id: c.id || `cat-${i}`,
        name: c.name || `Category ${i + 1}`,
        color: c.color || FLOW_COLORS[i % FLOW_COLORS.length].id,
      })),
      anyOrder: flow.repeat === "daily" && Boolean(flow.anyOrder),
      repeat: flow.repeat === "daily" ? "daily" : null,
      is1HrWork: Boolean(flow.is1HrWork || is1HrWorkFlowName(flow.name)),
      taskBank: Array.isArray(flow.taskBank)
        ? Array.from(
            new Set(
              flow.taskBank
                .map((t) => (typeof t === "string" ? t : t?.title || "").trim())
                .filter(Boolean)
            )
          ).slice(0, 150)
        : [],
      dayKey: flow.dayKey || null,
      startDate:
        typeof flow.startDate === "string" &&
        /^\d{4}-\d{2}-\d{2}$/.test(flow.startDate)
          ? flow.startDate
          : null,
      endDate:
        flow.repeat === "daily" &&
        typeof flow.endDate === "string" &&
        /^\d{4}-\d{2}-\d{2}$/.test(flow.endDate)
          ? flow.endDate
          : null,
      labelIds: Array.isArray(flow.labelIds)
        ? flow.labelIds.filter(Boolean).map((x) => String(x).trim()).filter(Boolean)
        : [],
      reports: Array.isArray(flow.reports)
        ? flow.reports.slice(0, 31).map((r) => ({
            dateKey: r.dateKey || "",
            pct: Number(r.pct) || 0,
            grade: r.grade || "F",
            feedback: r.feedback || "",
            done: Number(r.done) || 0,
            total: Number(r.total) || 0,
            categories: Array.isArray(r.categories)
              ? r.categories.map((c) => ({
                  id: c.id || "",
                  name: (c.name || "Category").slice(0, 32),
                  color: c.color || "",
                  done: Number(c.done) || 0,
                  total: Number(c.total) || 0,
                  pct: Number(c.pct) || 0,
                  grade: c.grade || "F",
                })).filter((c) => c.id)
              : [],
          }))
        : [],
      achievements: Array.isArray(flow.achievements)
        ? flow.achievements
            .filter((a) => a?.id)
            .map((a) => ({ id: String(a.id), unlockedAt: a.unlockedAt || null }))
            .slice(0, 50)
        : [],
      createdAt: flow.createdAt || new Date().toISOString(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function removeFollowFlowDoc(uid, flowId) {
  if (!uid || !flowId) return;
  await deleteDoc(doc(db, "users", uid, "followFlows", flowId));
}

export async function clearAllFollowFlowDocs(uid) {
  if (!uid) return 0;
  let total = 0;
  for (let pass = 0; pass < 2; pass += 1) {
    const snap = await getDocs(flowsRef(uid));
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
