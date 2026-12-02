import { useEffect, useMemo, useRef, useState } from "react";
import { Link, Navigate, useNavigate, useParams } from "react-router-dom";
import { ArrowDown, ArrowLeft, ArrowUp, Archive, Calendar, Check, CheckCircle2, ChevronDown, CornerDownRight, Lock, Pause, Pencil, Play, Plus, Repeat, RotateCcw, Sparkles, Star, Timer, Trash2, Trophy, X } from "lucide-react";
import OnePasswordGate from "../components/OnePasswordGate";
import DateStrip from "../components/DateStrip";
import RepeatCadencePicker from "../components/RepeatCadencePicker";
import { useTaskStore } from "../store/useTaskStore";
import { DEFAULT_FLOW_CATEGORY_ID, FLOW_COLORS, FLOW_COLOR_CATEGORIES, flowCategories, flowColorInk, flowColorValue, flowProgress, flowProgressInCategory, formatCarriedFromLabel, formatCarriedFromSubtext, get1HrTaskSuggestions, getStepCadenceLabel, getStepCadenceShortBadge, getStepNextActiveDay, is1HrWorkFlow, isEverydayActive, isFlowStepActiveOnDay, isFlowStepUnlocked, isStepMandatory, nextFlowCategoryColor, pruneDuplicate1HrFlows, stepCategoryId } from "../lib/flowService";
import { labelColorInk } from "../lib/quickTaskService";
import { calculateDayCount, daysBetween, formatFriendly, todayKey, toKey } from "../lib/date";
import { playTickSound, triggerConfetti } from "../lib/audioConfetti";

function CategoryColorRow({ value, onChange, label }) {
  const [activeCatTab, setActiveCatTab] = useState("all");
  const activeColorObj = FLOW_COLORS.find((c) => c.id === value || c.value === value) || FLOW_COLORS[0];
  const displayedCategories =
    activeCatTab === "all"
      ? FLOW_COLOR_CATEGORIES
      : FLOW_COLOR_CATEGORIES.filter((cat) => cat.id === activeCatTab);

  return (
    <div className="flow-cat-color-panel">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline", width: "100%", marginBottom: 6 }}>
        <span className="workspace-color-label">{label}</span>
        <span style={{ fontSize: "11px", color: "var(--muted)", fontWeight: 500 }}>
          {activeColorObj?.name || "Color"} · {FLOW_COLORS.length} shades
        </span>
      </div>

      <div className="label-category-tabs" role="tablist" aria-label="Tab color categories">
        <button
          type="button"
          role="tab"
          aria-selected={activeCatTab === "all"}
          className={`label-category-tab${activeCatTab === "all" ? " is-active" : ""}`}
          onClick={(e) => {
            e.preventDefault();
            e.stopPropagation();
            setActiveCatTab("all");
          }}
        >
          All ({FLOW_COLORS.length})
        </button>
        {FLOW_COLOR_CATEGORIES.map((cat) => (
          <button
            key={cat.id}
            type="button"
            role="tab"
            aria-selected={activeCatTab === cat.id}
            className={`label-category-tab${activeCatTab === cat.id ? " is-active" : ""}`}
            onClick={(e) => {
              e.preventDefault();
              e.stopPropagation();
              setActiveCatTab(cat.id);
            }}
          >
            {cat.name} ({cat.colors.length})
          </button>
        ))}
      </div>

      <div className="label-color-scroll-area" style={{ maxHeight: 160, width: "100%" }}>
        {displayedCategories.map((cat) => (
          <div key={cat.id} className="label-category-section">
            <div className="label-category-title">
              <span>{cat.name}</span>
              <span className="label-category-count">{cat.colors.length} shades</span>
            </div>
            <div className="flow-cat-color-row" role="radiogroup" aria-label={cat.name}>
              {cat.colors.map((c) => {
                const selected = value === c.id || value === c.value;
                return (
                  <button
                    key={c.id}
                    type="button"
                    role="radio"
                    aria-checked={selected}
                    aria-label={`${c.name} (${cat.name})`}
                    title={`${c.name} · ${cat.name}`}
                    className={`workspace-color-swatch${selected ? " is-selected" : ""}`}
                    style={{
                      background: c.value,
                      boxShadow: selected
                        ? `0 0 0 2px var(--canvas, #fff), 0 0 0 3.5px ${c.ink}`
                        : `inset 0 0 0 1px ${c.ink}33`,
                    }}
                    onClick={(e) => {
                      e.preventDefault();
                      e.stopPropagation();
                      onChange(c.id);
                    }}
                  >
                    {selected && (
                      <Check size={13} style={{ color: c.ink }} strokeWidth={2.8} />
                    )}
                  </button>
                );
              })}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

function EverydayMiniCalendar({ flow }) {
  const today = todayKey();
  const live = flowProgress(flow, today);
  const byKey = useMemo(() => {
    const map = {};
    (flow.reports || []).forEach((r) => {
      if (r?.dateKey) map[r.dateKey] = r;
    });
    return map;
  }, [flow.reports]);

  const cells = useMemo(() => {
    const list = [];
    const created = flow.createdAt ? toKey(flow.createdAt) : null;
    for (let i = 13; i >= 0; i -= 1) {
      const d = new Date();
      d.setDate(d.getDate() - i);
      const key = toKey(d);
      const beforeStart = created && key < created;
      const afterEnd = flow.endDate && key > flow.endDate;
      let pct = null;
      let grade = null;
      if (!beforeStart && !afterEnd) {
        if (key === today) {
          const hasActive = (flow.steps || []).some((s) => isFlowStepActiveOnDay(s, today));
          pct = hasActive || live.total > 0 ? live.pct : null;
        } else if (byKey[key]) {
          pct = byKey[key].pct;
          grade = byKey[key].grade;
        }
      }
      list.push({
        key,
        day: d.getDate(),
        wd: d.toLocaleDateString(undefined, { weekday: "narrow" }),
        pct,
        grade,
        isToday: key === today,
        empty: pct === null,
      });
    }
    return list;
  }, [byKey, flow.createdAt, flow.endDate, flow.steps, live.pct, live.total, today]);

  return (
    <section className="flow-mini-cal" aria-label="Daily completion calendar">
      <div className="flow-mini-cal-head">
        <h2>Daily pulse</h2>
        <p>Last 14 days — % of that day’s active steps done</p>
      </div>
      <div className="flow-mini-cal-grid" role="list">
        {cells.map((cell) => {
          const tone =
            cell.empty ? "empty" : cell.pct >= 90 ? "high" : cell.pct >= 60 ? "mid" : "low";
          return (
            <div
              key={cell.key}
              role="listitem"
              className={`flow-mini-cal-cell is-${tone}${cell.isToday ? " is-today" : ""}`}
              title={
                cell.empty
                  ? formatFriendly(cell.key)
                  : `${formatFriendly(cell.key)} · ${cell.pct}%${cell.grade ? ` · ${cell.grade}` : ""}`
              }
            >
              <span className="flow-mini-cal-wd">{cell.wd}</span>
              <strong className="flow-mini-cal-day">{cell.day}</strong>
              <em className="flow-mini-cal-pct">{cell.empty ? "—" : `${cell.pct}%`}</em>
            </div>
          );
        })}
      </div>
    </section>
  );
}

function getStepDurationInfo(step, day) {
  if (!step?.startDate && !step?.endDate && !step?.gapDays) return null;
  const cadence = step?.gapDays > 0 ? getStepCadenceLabel(step.gapDays) : null;

  if (step.startDate && step.endDate) {
    const totalDays = calculateDayCount(step.startDate, step.endDate);
    if (!totalDays) return null;

    const baseLabel = totalDays === 1 ? "1 day total" : `${totalDays} days total`;
    const label = cadence ? `${baseLabel} · ${cadence}` : baseLabel;
    let sub = null;
    if (day >= step.startDate && day <= step.endDate) {
      const elapsed = daysBetween(step.startDate, day) + 1;
      sub = `Day ${elapsed}`;
    }

    return {
      label,
      sub,
      tooltip: `${formatFriendly(step.startDate)} – ${formatFriendly(step.endDate)} (${baseLabel})${cadence ? ` · ${cadence}` : ""}`,
    };
  }

  if (step.startDate && step.startDate <= day) {
    const elapsed = daysBetween(step.startDate, day) + 1;
    const baseLabel = `${elapsed} days active`;
    const label = cadence ? `${baseLabel} · ${cadence}` : baseLabel;
    return {
      label,
      sub: null,
      tooltip: `Started ${formatFriendly(step.startDate)}${cadence ? ` · ${cadence}` : ""}`,
    };
  }

  if (step.endDate && step.endDate >= day) {
    const daysLeft = daysBetween(day, step.endDate);
    const baseLabel = `${daysLeft} days left`;
    const label = cadence ? `${baseLabel} · ${cadence}` : baseLabel;
    return {
      label,
      sub: null,
      tooltip: `Until ${formatFriendly(step.endDate)}${cadence ? ` · ${cadence}` : ""}`,
    };
  }

  if (cadence) {
    return {
      label: cadence,
      sub: null,
      tooltip: `Repeats: ${cadence}`,
    };
  }

  return null;
}

export default function FlowPage() {
  const { flowId } = useParams();
  const navigate = useNavigate();
  const followFlows = useTaskStore((s) => s.followFlows);
  const quickLabels = useTaskStore((s) => s.quickLabels) || [];
  const addFlowStep = useTaskStore((s) => s.addFlowStep);
  const updateFlowStep = useTaskStore((s) => s.updateFlowStep);
  const toggleFlowStep = useTaskStore((s) => s.toggleFlowStep);
  const toggleFlowStepMandatory = useTaskStore((s) => s.toggleFlowStepMandatory);
  const deleteFlowStep = useTaskStore((s) => s.deleteFlowStep);
  const reorderFlowSteps = useTaskStore((s) => s.reorderFlowSteps);
  const renameFollowFlow = useTaskStore((s) => s.renameFollowFlow);
  const updateFollowFlow = useTaskStore((s) => s.updateFollowFlow);
  const addFlowCategory = useTaskStore((s) => s.addFlowCategory);
  const renameFlowCategory = useTaskStore((s) => s.renameFlowCategory);
  const setFlowCategoryColor = useTaskStore((s) => s.setFlowCategoryColor);
  const deleteFlowCategory = useTaskStore((s) => s.deleteFlowCategory);
  const clearToday1HrSteps = useTaskStore((s) => s.clearToday1HrSteps);
  const remove1HrTaskSuggestion = useTaskStore((s) => s.remove1HrTaskSuggestion);
  const deleteFollowFlow = useTaskStore((s) => s.deleteFollowFlow);
  const rollEverydayFlows = useTaskStore((s) => s.rollEverydayFlows);
  const batchUpdateFlowStepsDates = useTaskStore((s) => s.batchUpdateFlowStepsDates);
  const batchUpdateFlowStepsMandatory = useTaskStore((s) => s.batchUpdateFlowStepsMandatory);
  const soundEnabled = useTaskStore((s) => s.soundEnabled);
  const focusTimer = useTaskStore((s) => s.focusTimer);
  const pausedTaskTimers = useTaskStore((s) => s.pausedTaskTimers) || {};
  const setFocusTimer = useTaskStore((s) => s.setFocusTimer);

  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState("");
  const [startDraft, setStartDraft] = useState("");
  const [endStepDraft, setEndStepDraft] = useState("");
  const [gapDraft, setGapDraft] = useState(0);
  const [daysOfWeekDraft, setDaysOfWeekDraft] = useState(null);
  const [mandatoryDraft, setMandatoryDraft] = useState(false);
  const [titleDraft, setTitleDraft] = useState("");
  const [startFlowDraft, setStartFlowDraft] = useState("");
  const [endDraft, setEndDraft] = useState("");
  const [gate, setGate] = useState(null);
  const [switchOpen, setSwitchOpen] = useState(false);
  const [activeCategoryId, setActiveCategoryId] = useState(null);
  const [addingCat, setAddingCat] = useState(false);
  const [catDraft, setCatDraft] = useState("");
  const [catColorId, setCatColorId] = useState(FLOW_COLORS[1].id);
  const [selectedStepIds, setSelectedStepIds] = useState(() => new Set());
  const [batchStartDate, setBatchStartDate] = useState("");
  const [batchEndDate, setBatchEndDate] = useState("");
  const [batchCadence, setBatchCadence] = useState({ gapDays: null, daysOfWeek: null, isKeepCurrent: true });
  const [batchFeedback, setBatchFeedback] = useState("");
  const [archivedOpen, setArchivedOpen] = useState(false);
  const [lastAddedDates, setLastAddedDates] = useState(null);
  const [selectedDate, setSelectedDate] = useState(() => todayKey());
  const switchRef = useRef(null);

  const flow = useMemo(
    () => (followFlows || []).find((f) => f.id === flowId),
    [followFlows, flowId]
  );

  const flowList = useMemo(() => pruneDuplicate1HrFlows(followFlows || []), [followFlows]);

  useEffect(() => {
    let midnightTimer = null;
    const syncMidnightAndRoll = () => {
      const fresh = todayKey();
      setSelectedDate((prev) => (prev < fresh ? fresh : prev));
      rollEverydayFlows();
    };
    const scheduleNextMidnight = () => {
      const now = new Date();
      const nextMidnight = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, 0, 0, 1);
      const waitMs = Math.max(1000, nextMidnight.getTime() - now.getTime());
      midnightTimer = window.setTimeout(() => {
        syncMidnightAndRoll();
        scheduleNextMidnight();
      }, waitMs);
    };
    syncMidnightAndRoll();
    scheduleNextMidnight();
    const id = window.setInterval(syncMidnightAndRoll, 30_000);
    const onVisible = () => {
      if (document.visibilityState === "visible") syncMidnightAndRoll();
    };
    window.addEventListener("focus", syncMidnightAndRoll);
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      window.clearInterval(id);
      if (midnightTimer) window.clearTimeout(midnightTimer);
      window.removeEventListener("focus", syncMidnightAndRoll);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [rollEverydayFlows]);

  useEffect(() => {
    if (!switchOpen) return undefined;
    function onDoc(e) {
      if (switchRef.current && !switchRef.current.contains(e.target)) {
        setSwitchOpen(false);
      }
    }
    function onKey(e) {
      if (e.key === "Escape") setSwitchOpen(false);
    }
    document.addEventListener("mousedown", onDoc);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDoc);
      document.removeEventListener("keydown", onKey);
    };
  }, [switchOpen]);

  useEffect(() => {
    setTitleDraft(flow?.name || "");
    setStartFlowDraft(flow?.startDate || "");
    setEndDraft(flow?.endDate || "");
  }, [flow?.id, flow?.name, flow?.startDate, flow?.endDate]);

  useEffect(() => {
    if (editing) {
      setTitleDraft(flow?.name || "");
      setStartFlowDraft(flow?.startDate || "");
      setEndDraft(flow?.endDate || "");
    }
  }, [editing, flow?.name, flow?.startDate, flow?.endDate]);

  useEffect(() => {
    if (flow && is1HrWorkFlow(flow)) {
      const today = todayKey();
      const hasUntaggedSteps = (flow.steps || []).some((s) => !s.dateKey);
      if (hasUntaggedSteps || flow.dayKey !== today) {
        rollEverydayFlows();
      }
    }
  }, [flow, rollEverydayFlows]);

  const isEveryday = flow?.repeat === "daily";
  const is1HrFlow = is1HrWorkFlow(flow);
  const categories = isEveryday ? flowCategories(flow) : [];
  const activeCat = categories.some((c) => c.id === activeCategoryId)
    ? activeCategoryId
    : categories[0]?.id || null;

  const previousStepDates = useMemo(() => {
    if (
      lastAddedDates &&
      (lastAddedDates.startDate ||
        lastAddedDates.endDate ||
        lastAddedDates.gapDays ||
        (Array.isArray(lastAddedDates.daysOfWeek) && lastAddedDates.daysOfWeek.length > 0))
    ) {
      return lastAddedDates;
    }
    const flowSteps = flow?.steps || [];
    const catSteps = flowSteps.filter((s) => stepCategoryId(s, flow) === activeCat);
    const withDatesInCat = [...catSteps].reverse().find(
      (s) => s.startDate || s.endDate || s.gapDays || (Array.isArray(s.daysOfWeek) && s.daysOfWeek.length > 0)
    );
    if (withDatesInCat) {
      return {
        startDate: withDatesInCat.startDate || "",
        endDate: withDatesInCat.endDate || "",
        gapDays: withDatesInCat.gapDays || 0,
        daysOfWeek: withDatesInCat.daysOfWeek || null,
      };
    }
    const anyWithDates = [...flowSteps].reverse().find(
      (s) => s.startDate || s.endDate || s.gapDays || (Array.isArray(s.daysOfWeek) && s.daysOfWeek.length > 0)
    );
    if (anyWithDates) {
      return {
        startDate: anyWithDates.startDate || "",
        endDate: anyWithDates.endDate || "",
        gapDays: anyWithDates.gapDays || 0,
        daysOfWeek: anyWithDates.daysOfWeek || null,
      };
    }
    if (flow?.startDate || flow?.endDate) {
      return { startDate: flow.startDate || "", endDate: flow.endDate || "", gapDays: 0, daysOfWeek: null };
    }
    return null;
  }, [lastAddedDates, flow, activeCat]);

  useEffect(() => {
    if (!editing) {
      setSelectedStepIds(new Set());
      setBatchFeedback("");
    }
  }, [editing]);

  useEffect(() => {
    setSelectedStepIds(new Set());
    setBatchFeedback("");
  }, [activeCat]);

  const flowDayCounts = useMemo(() => {
    if (!isEveryday || is1HrFlow || !flow) return {};
    const map = {};
    const base = new Date();
    base.setHours(0, 0, 0, 0);
    // Span 14 days before today and 35 days into the future
    for (let offset = -14; offset <= 35; offset += 1) {
      const d = new Date(base);
      d.setDate(base.getDate() + offset);
      const dKey = toKey(d);
      const activeCount = (flow.steps || []).filter((s) => isFlowStepActiveOnDay(s, dKey)).length;
      if (activeCount > 0) {
        map[dKey] = activeCount;
      }
    }
    return map;
  }, [flow, isEveryday, is1HrFlow]);

  if (followFlows?.length && !flow) {
    const oneHr = followFlows.find((f) => is1HrWorkFlow(f));
    if (oneHr && flowId && (flowId.toLowerCase().includes("1hr") || flowId.toLowerCase().includes("1-hr"))) {
      return <Navigate to={`/app/flows/${oneHr.id}`} replace />;
    }
    return <Navigate to="/app/flows" replace />;
  }

  if (!flow) {
    return (
      <div className="page narrow-page page-flow">
        <p className="flow-loading">Loading flow…</p>
      </div>
    );
  }

  const day = !is1HrFlow && selectedDate ? selectedDate : todayKey();
  const isViewingToday = day === todayKey();
  const prog = flowProgress(flow, day);
  const steps = flow.steps || [];
  const everydayActive = isEveryday && isEverydayActive(flow, day);
  const anyOrder = isEveryday && Boolean(flow.anyOrder);
  const activeCatMeta = categories.find((c) => c.id === activeCat) || null;
  const themeBg = isEveryday && activeCatMeta
    ? flowColorValue(activeCatMeta.color)
    : flow.color;
  const ink = flowColorInk(isEveryday && activeCatMeta ? activeCatMeta.color : flow.color);
  const is1HrStepActive = (s) => (s.dateKey === day || !s.dateKey || !s.done);
  const isStepArchived = (s) => isEveryday && !is1HrFlow && Boolean(s.endDate && s.endDate < day);
  const isArchivedTab = activeCat === "archived";

  const allFlowArchivedSteps = isEveryday && !is1HrFlow
    ? steps.filter((s) => isStepArchived(s))
    : [];

  const visibleSteps = is1HrFlow
    ? (categories.length > 1 && activeCat
        ? steps.filter((s) => is1HrStepActive(s) && stepCategoryId(s, flow) === activeCat)
        : steps.filter(is1HrStepActive))
    : isArchivedTab
      ? allFlowArchivedSteps
      : isEveryday && activeCat
        ? steps.filter((s) => stepCategoryId(s, flow) === activeCat)
        : steps;

  const activeVisibleSteps = isArchivedTab
    ? allFlowArchivedSteps
    : visibleSteps.filter((s) => !isStepArchived(s));
  const archivedSteps = isArchivedTab
    ? allFlowArchivedSteps
    : visibleSteps.filter((s) => isStepArchived(s));

  const flowLabels = (flow.labelIds || [])
    .map((id) => quickLabels.find((l) => l.id === id))
    .filter(Boolean);
  const suggestions = is1HrFlow ? get1HrTaskSuggestions(flow) : [];

  function toggleSelectAll() {
    if (selectedStepIds.size === visibleSteps.length && visibleSteps.length > 0) {
      setSelectedStepIds(new Set());
    } else {
      setSelectedStepIds(new Set(visibleSteps.map((s) => s.id)));
    }
  }

  function toggleSelectStep(id) {
    setSelectedStepIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  function handleApplyBatchDates() {
    if (selectedStepIds.size === 0) return;
    if (!batchStartDate && !batchEndDate && batchCadence.isKeepCurrent) return;
    const updates = {};
    if (batchStartDate) updates.startDate = batchStartDate;
    if (batchEndDate) updates.endDate = batchEndDate;
    if (!batchCadence.isKeepCurrent) {
      if (Array.isArray(batchCadence.daysOfWeek) && batchCadence.daysOfWeek.length > 0) {
        updates.daysOfWeek = batchCadence.daysOfWeek;
        updates.gapDays = null;
        if (!batchStartDate) {
          updates.startDate = todayKey();
        }
      } else {
        const g = Number(batchCadence.gapDays);
        updates.gapDays = g > 0 ? g : null;
        updates.daysOfWeek = null;
        if (g > 0 && !batchStartDate) {
          updates.startDate = todayKey();
        }
      }
    }
    batchUpdateFlowStepsDates(flow.id, Array.from(selectedStepIds), updates);
    if (soundEnabled) playTickSound();
    setBatchFeedback(`Updated ${selectedStepIds.size} ${selectedStepIds.size === 1 ? "step" : "steps"}!`);
    setTimeout(() => setBatchFeedback(""), 3500);
  }

  function handleClearBatchDates() {
    if (selectedStepIds.size === 0) return;
    batchUpdateFlowStepsDates(flow.id, Array.from(selectedStepIds), {
      startDate: null,
      endDate: null,
      gapDays: null,
      daysOfWeek: null,
    });
    if (soundEnabled) playTickSound();
    setBatchFeedback(`Cleared dates & cadence for ${selectedStepIds.size} ${selectedStepIds.size === 1 ? "step" : "steps"}`);
    setTimeout(() => setBatchFeedback(""), 3500);
  }

  function handleBatchMandatory(isMandatory) {
    if (selectedStepIds.size === 0) return;
    batchUpdateFlowStepsMandatory(flow.id, Array.from(selectedStepIds), isMandatory);
    if (soundEnabled) playTickSound();
    setBatchFeedback(
      isMandatory
        ? `Marked ${selectedStepIds.size} ${selectedStepIds.size === 1 ? "step" : "steps"} as Mandatory (⭐)`
        : `Removed star from ${selectedStepIds.size} ${selectedStepIds.size === 1 ? "step" : "steps"}`
    );
    setTimeout(() => setBatchFeedback(""), 3500);
  }

  function submitStep() {
    if (isEveryday && !everydayActive) return;
    if (isArchivedTab) return;
    const sDate = isEveryday && startDraft ? startDraft : null;
    const eDate = isEveryday && endStepDraft ? endStepDraft : null;
    const hasWeekdays = isEveryday && Array.isArray(daysOfWeekDraft) && daysOfWeekDraft.length > 0;
    const gap = isEveryday && !hasWeekdays && gapDraft > 0 ? gapDraft : null;
    const days = hasWeekdays ? daysOfWeekDraft : null;
    const hasCadence = Boolean(gap || days);
    const added = addFlowStep(flow.id, draft, {
      startDate: sDate || (hasCadence ? todayKey() : null),
      endDate: eDate,
      gapDays: gap,
      daysOfWeek: days,
      categoryId: isEveryday ? activeCat : null,
      isMandatory: isEveryday ? mandatoryDraft : false,
    });
    if (added) {
      if (sDate || eDate || hasCadence) {
        setLastAddedDates({
          startDate: sDate || (hasCadence ? todayKey() : null),
          endDate: eDate,
          gapDays: gap,
          daysOfWeek: days,
        });
      }
      setDraft("");
      setStartDraft("");
      setEndStepDraft("");
      setGapDraft(0);
      setDaysOfWeekDraft(null);
      setMandatoryDraft(false);
    }
  }

  function stepWindowLabel(step) {
    if (!isEveryday) return null;
    if (step.startDate && step.startDate > day) {
      const totalDays = calculateDayCount(step.startDate, step.endDate);
      return `Starts ${formatFriendly(step.startDate)}${totalDays ? ` · ${totalDays} days total` : ""}`;
    }
    if (step.endDate && step.endDate < day) {
      return `Ended ${formatFriendly(step.endDate)}`;
    }
    const bits = [];
    const hasRepeat =
      (step.gapDays && Number(step.gapDays) > 0) ||
      (Array.isArray(step.daysOfWeek) && step.daysOfWeek.length > 0);
    if (hasRepeat) {
      const isActiveToday = isFlowStepActiveOnDay(step, day);
      const nextActive = getStepNextActiveDay(step, day);
      if (!isActiveToday && nextActive) {
        bits.push(`Off day · Next: ${formatFriendly(nextActive)}`);
      } else {
        bits.push(getStepCadenceLabel(step));
      }
    }
    if (step.startDate && step.endDate) {
      const totalDays = calculateDayCount(step.startDate, step.endDate);
      if (totalDays) {
        bits.push(`${totalDays} days total`);
      }
      bits.push(`Until ${formatFriendly(step.endDate)}`);
    } else {
      if (step.startDate && step.startDate === day) bits.push("Starts today");
      if (step.endDate) bits.push(`Until ${formatFriendly(step.endDate)}`);
    }
    return bits.length ? bits.join(" · ") : null;
  }

  function handleStepTimerToggle(step) {
    if (!step || !flow) return;
    const isStepTimer = focusTimer?.taskId === step.id && focusTimer?.flowId === flow.id;
    if (isStepTimer && (focusTimer?.secondsLeft ?? 0) > 0) {
      setFocusTimer((prev) => ({ ...prev, running: !prev.running }));
      if (soundEnabled) playTickSound();
      return;
    }

    if (isStepTimer && (focusTimer?.secondsLeft ?? 0) <= 0) {
      window.dispatchEvent(new CustomEvent("open-focus-timer"));
      return;
    }

    const saved = pausedTaskTimers?.[step.id];
    const hasSaved = Boolean(saved && Number(saved.secondsLeft) > 0);
    setFocusTimer({
      active: true,
      taskId: step.id,
      taskTitle: step.title,
      flowId: flow.id,
      secondsLeft: hasSaved ? Number(saved.secondsLeft) : 60 * 60,
      durationSeconds: hasSaved && Number(saved.durationSeconds) > 0 ? Number(saved.durationSeconds) : 60 * 60,
      mode: saved?.mode || "oneHour",
      running: true,
      sessionId: null,
      extendedMinutes: saved?.extendedMinutes || 0,
      autoCompleted: false,
    });
    if (soundEnabled) playTickSound();
    window.dispatchEvent(new CustomEvent("open-focus-timer"));
  }

  function saveTitle() {
    const clean = titleDraft.trim();
    if (!clean) {
      setTitleDraft(flow.name);
      return;
    }
    if (clean !== flow.name) renameFollowFlow(flow.id, clean);
  }

  function saveFlowStartDate() {
    if (!isEveryday) return;
    const next = startFlowDraft || null;
    if ((flow.startDate || null) !== next) {
      updateFollowFlow(flow.id, { startDate: next });
    }
  }

  function saveEndDate() {
    if (!isEveryday) return;
    const next = endDraft || null;
    if ((flow.endDate || null) !== next) {
      if (next && startFlowDraft && next < startFlowDraft) {
        setStartFlowDraft(next);
        updateFollowFlow(flow.id, { startDate: next, endDate: next });
      } else {
        updateFollowFlow(flow.id, { endDate: next });
      }
    }
  }

  function toggleFlowLabel(labelId) {
    const cur = Array.isArray(flow.labelIds) ? flow.labelIds : [];
    const next = cur.includes(labelId)
      ? cur.filter((x) => x !== labelId)
      : [...cur, labelId];
    updateFollowFlow(flow.id, { labelIds: next });
  }

  function requestEdit() {
    if (editing) {
      saveTitle();
      saveFlowStartDate();
      saveEndDate();
      setEditing(false);
      return;
    }
    setGate({ type: "edit" });
  }

  function goFlow(id) {
    setSwitchOpen(false);
    if (!id || id === flowId) return;
    setEditing(false);
    navigate(`/app/flows/${id}`);
  }

  function runGateConfirm() {
    if (!gate) return;
    if (gate.type === "edit") {
      setEditing(true);
    } else if (gate.type === "delete-flow") {
      deleteFollowFlow(flow.id);
      setGate(null);
      navigate("/app/flows");
      return;
    } else if (gate.type === "delete-step" && gate.stepId) {
      deleteFlowStep(flow.id, gate.stepId);
    } else if (gate.type === "delete-category" && gate.categoryId) {
      deleteFlowCategory(flow.id, gate.categoryId);
      if (activeCategoryId === gate.categoryId) setActiveCategoryId(null);
    } else if (gate.type === "reset-1hr-today") {
      clearToday1HrSteps(flow.id);
    }
    setGate(null);
  }

  const gateTitle =
    gate?.type === "edit"
      ? "Edit this flow"
      : gate?.type === "delete-step"
        ? `Delete step “${gate.title || ""}”`
        : gate?.type === "delete-category"
          ? `Delete category “${gate.title || ""}”`
          : gate?.type === "reset-1hr-today"
            ? "Start fresh today?"
            : `Delete flow “${flow.name}”`;

  const gateDescription =
    gate?.type === "edit"
      ? isEveryday
        ? "Answer your One Password question to rename, set end date, labels, categories, or edit steps."
        : "Answer your One Password question to rename, reorder, or remove steps."
      : gate?.type === "delete-step"
        ? "Answer your One Password question to delete this step."
        : gate?.type === "delete-category"
          ? "Steps in this tab move to another category. Answer your One Password question to continue."
          : gate?.type === "reset-1hr-today"
            ? "This will clear today’s active steps so you can start fresh. Your tasks remain safely saved in the suggestions tray below. Answer your One Password question to continue."
            : "This removes the whole step path. Answer your One Password question to continue.";

  function renderStepItem(step, visIndex, isArchived = false) {
    const index = steps.findIndex((s) => s.id === step.id);
    const onToday = is1HrFlow
      ? is1HrStepActive(step)
      : (!isEveryday || isFlowStepActiveOnDay(step, day));
    const unlocked = isFlowStepUnlocked(steps, index, day, isEveryday, {
      anyOrder: is1HrFlow ? true : anyOrder,
      categoryId: activeCat || step.categoryId,
    });
    const isActive = onToday && unlocked && !step.done;
    const locked = onToday && !unlocked;
    const scheduled = isEveryday && !onToday;
    const windowLabel = stepWindowLabel(step);
    let todayOrd = 0;
    if (onToday && isEveryday && !isArchived) {
      for (let i = 0; i <= visIndex; i += 1) {
        const prev = activeVisibleSteps[i];
        if (prev && (is1HrFlow ? is1HrStepActive(prev) : isFlowStepActiveOnDay(prev, day))) todayOrd += 1;
      }
    }
    const stepCatId = isEveryday ? stepCategoryId(step, flow) : null;
    const catObj = isEveryday ? (categories.find((c) => c.id === stepCatId) || activeCatMeta) : null;
    const stepCategoryName = catObj?.name || null;
    const isStep1Hr = is1HrFlow;
    const stepBg = flowColorValue(catObj?.color || flow.color);
    const stepInk = flowColorInk(catObj?.color || flow.color);

    const isStepTimer = focusTimer?.taskId === step.id && focusTimer?.flowId === flow.id;
    const savedStepTimer = !isStepTimer ? pausedTaskTimers?.[step.id] : null;
    const hasSavedTimer = Boolean(savedStepTimer && Number(savedStepTimer.secondsLeft) > 0);
    const stepDuration = isStepTimer
      ? (Number(focusTimer?.durationSeconds) || 3600)
      : (Number(savedStepTimer?.durationSeconds) || 3600);
    const isTimerRunning = isStepTimer && Boolean(focusTimer?.running);
    const isTimerActive = Boolean(
      (isStepTimer && (focusTimer?.active || focusTimer?.running || focusTimer?.secondsLeft < stepDuration)) ||
      hasSavedTimer
    );
    let timerTimeStr = "1h";
    if (isStepTimer || hasSavedTimer) {
      const sec = Math.max(
        0,
        Number(isStepTimer ? (focusTimer.secondsLeft ?? stepDuration) : savedStepTimer.secondsLeft)
      );
      const m = Math.floor(sec / 60);
      const s = sec % 60;
      timerTimeStr = `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
    }

    const isSelected = selectedStepIds.has(step.id);

    return (
      <li
        key={step.id}
        className={`flow-step${step.done && onToday ? " is-done" : ""}${isActive ? " is-active" : ""}${locked ? " is-locked" : ""}${scheduled ? " is-scheduled" : ""}${isArchived ? " is-archived" : ""}${isSelected ? " is-selected" : ""}${editing ? " is-editing" : ""}`}
        style={{
          "--step-bg": stepBg,
          "--step-ink": stepInk,
        }}
      >
        <div className="flow-step-rail" aria-hidden="true">
          {editing && isEveryday && !is1HrFlow ? (
            <button
              type="button"
              className={`flow-step-node flow-step-select-node${isSelected ? " is-selected" : ""}`}
              onClick={(e) => {
                e.stopPropagation();
                toggleSelectStep(step.id);
              }}
              title={isSelected ? "Deselect this step" : "Select step to batch change dates"}
              aria-label={`Select ${step.title}`}
            >
              {isSelected && <Check size={13} strokeWidth={3} />}
            </button>
          ) : (
            <button
              type="button"
              className="flow-step-node"
              disabled={locked || editing || scheduled || isArchived || (isEveryday && !everydayActive) || (isEveryday && !isViewingToday)}
              onClick={() => {
                if (!editing && !isArchived && onToday && unlocked && (!isEveryday || everydayActive) && (isViewingToday || !isEveryday)) {
                  const willBeDone = !step.done;
                  toggleFlowStep(flow.id, step.id);
                  if (willBeDone) {
                    if (soundEnabled) playTickSound();
                    triggerConfetti();
                    if (focusTimer?.taskId === step.id) {
                      setFocusTimer({
                        abortedTaskId: step.id,
                        running: false,
                        active: false,
                        taskId: null,
                        flowId: null,
                        taskTitle: "",
                        mode: "focus",
                        secondsLeft: 1500,
                        durationSeconds: 1500,
                        targetEndTime: null,
                        autoCompleted: false,
                      });
                    }
                  }
                }
              }}
              aria-label={
                isArchived
                  ? `Archived: ${step.title}`
                  : isEveryday && !isViewingToday
                    ? onToday
                      ? `Scheduled for ${formatFriendly(day)} (Preview only)`
                      : `Not scheduled on ${formatFriendly(day)}`
                    : scheduled
                      ? windowLabel || "Not active today"
                      : locked
                        ? "Locked until previous step is done"
                        : step.done
                          ? "Mark as not done"
                          : "Mark as done"
              }
            >
              {onToday && step.done ? (
                <Check size={14} />
              ) : isArchived ? (
                <Archive size={12} />
              ) : locked || scheduled ? (
                <Lock size={12} />
              ) : null}
            </button>
          )}
        </div>

        <div className="flow-step-body">
          <div
            className="flow-step-main"
            onClick={editing && isEveryday && !is1HrFlow ? () => toggleSelectStep(step.id) : undefined}
            style={editing && isEveryday && !is1HrFlow ? { cursor: "pointer" } : undefined}
          >
            <div className="flow-step-meta-row">
              <span className="flow-step-index">
                {isArchived
                  ? "Archived"
                  : isEveryday && onToday
                    ? (isViewingToday ? `Today ${todayOrd}` : `${formatFriendly(day)} · #${todayOrd}`)
                    : isEveryday && !onToday
                      ? "Not scheduled"
                      : `Step ${visIndex + 1}`}
              </span>
              {isArchived && stepCategoryName && (
                <span
                  className="flow-step-cat-chip"
                  style={{
                    background: catObj?.color ? flowColorValue(catObj.color) : "#f1f5f9",
                    color: catObj?.color ? flowColorInk(catObj.color) : "#0f172a",
                  }}
                >
                  {stepCategoryName}
                </span>
              )}
              {isEveryday && !isArchived && (
                <button
                  type="button"
                  className={`flow-step-star-badge${isStepMandatory(step) ? " is-starred" : " is-optional"}`}
                  onClick={(e) => {
                    e.stopPropagation();
                    toggleFlowStepMandatory(flow.id, step.id);
                    if (soundEnabled) playTickSound();
                  }}
                  title={
                    isStepMandatory(step)
                      ? "Mandatory (⭐) — Click to remove star"
                      : "Click to mark as Mandatory (⭐)"
                  }
                  aria-label={isStepMandatory(step) ? "Marked as mandatory" : "Mark as mandatory"}
                >
                  <Star
                    size={12}
                    fill={isStepMandatory(step) ? "#eab308" : "none"}
                    color={isStepMandatory(step) ? "#ca8a04" : "var(--muted, #94a3b8)"}
                  />
                  {isStepMandatory(step) && <span>Mandatory</span>}
                </button>
              )}
              {isEveryday && !isArchived && ((step.gapDays > 0) || (Array.isArray(step.daysOfWeek) && step.daysOfWeek.length > 0)) && (
                <span
                  className="flow-step-gap-badge"
                  title={`Repeats ${getStepCadenceLabel(step)}`}
                >
                  <Repeat size={10} />
                  <span>{getStepCadenceShortBadge(step)}</span>
                </span>
              )}
              {is1HrFlow && formatCarriedFromLabel(step, day, savedStepTimer) && (
                <span
                  className="flow-step-shifted-badge"
                  title={`Unfinished task shifted forward from ${formatCarriedFromSubtext(step, day, savedStepTimer) || "previous day"}`}
                >
                  <CornerDownRight size={11} aria-hidden="true" />
                  <span>{formatCarriedFromLabel(step, day, savedStepTimer)}</span>
                </span>
              )}
              {isEveryday && !isArchived && !isViewingToday && (
                <span
                  className={`flow-step-schedule-pill ${onToday ? "is-active-on-day" : "is-off-on-day"}`}
                  title={
                    onToday
                      ? `Task will be active on ${formatFriendly(day)}`
                      : `Task will NOT appear on ${formatFriendly(day)}`
                  }
                >
                  {onToday ? `Active on ${formatFriendly(day)} ✓` : `Off day on this date`}
                </span>
              )}
            </div>
            {editing ? (
              <input
                type="text"
                className="flow-step-title-input"
                defaultValue={step.title}
                key={`edit-${step.id}-${step.title}`}
                onClick={(e) => e.stopPropagation()}
                onBlur={(e) => {
                  const next = e.target.value.trim();
                  if (next && next !== step.title) {
                    updateFlowStep(flow.id, step.id, { title: next });
                  }
                }}
                onKeyDown={(e) => {
                  if (e.key === "Enter") {
                    e.preventDefault();
                    e.currentTarget.blur();
                  } else if (e.key === "Escape") {
                    e.currentTarget.value = step.title;
                    e.currentTarget.blur();
                  }
                }}
                maxLength={120}
                aria-label={`Edit step ${step.title}`}
              />
            ) : (
              <strong className="flow-step-title">{step.title}</strong>
            )}
            <span className="flow-step-status">
              {isArchived ? (
                <>
                  <span>Ended {step.endDate ? formatFriendly(step.endDate) : ""}</span>
                  {stepCategoryName && (
                    <span className="flow-step-status-cat"> · Tab: {stepCategoryName}</span>
                  )}
                </>
              ) : scheduled ? (
                (step.gapDays > 0 || (Array.isArray(step.daysOfWeek) && step.daysOfWeek.length > 0)) ? (
                  <span className="flow-step-gap-hint">
                    Off day (Next: {formatFriendly(getStepNextActiveDay(step, day)) || "Scheduled"})
                  </span>
                ) : (
                  windowLabel || "Not today"
                )
              ) : step.done ? (
                "Done"
              ) : isStep1Hr && isTimerRunning ? (
                <>
                  <span>
                    {focusTimer?.extendedMinutes > 0
                      ? `Extended mode · +${focusTimer.extendedMinutes}m`
                      : "Running"}
                  </span>
                  {formatCarriedFromSubtext(step, day, savedStepTimer) ? (
                    <span className="flow-step-carried-hint">
                      {" · Carried from "}
                      {formatCarriedFromSubtext(step, day, savedStepTimer)}
                    </span>
                  ) : null}
                </>
              ) : isStep1Hr && isTimerActive ? (
                <>
                  <span>Paused · {timerTimeStr}</span>
                  {formatCarriedFromSubtext(step, day, savedStepTimer) ? (
                    <span className="flow-step-carried-hint">
                      {" · Carried from "}
                      {formatCarriedFromSubtext(step, day, savedStepTimer)}
                    </span>
                  ) : null}
                </>
              ) : isStep1Hr && formatCarriedFromSubtext(step, day, savedStepTimer) ? (
                <span className="flow-step-carried-hint">
                  Carried from {formatCarriedFromSubtext(step, day, savedStepTimer)} — finish today
                </span>
              ) : locked ? (
                "Locked"
              ) : anyOrder ? (
                "Open"
              ) : (
                "Do this next"
              )}
            </span>
            {!isArchived && onToday && windowLabel && !scheduled && (
              <span className="flow-step-window">{windowLabel}</span>
            )}
          </div>

          {!editing && onToday && isStep1Hr && (
            <div className="flow-step-timer-wrap">
              <button
                type="button"
                className={`flow-step-timer-btn${isTimerActive ? " is-active" : ""}${isTimerRunning ? " is-running" : ""}${step.done ? " is-done" : ""}`}
                disabled={locked || scheduled}
                onClick={(e) => {
                  e.stopPropagation();
                  handleStepTimerToggle(step);
                }}
                title={
                  step.done && isStepTimer
                    ? "1-hour session completed! Click to view details or extend"
                    : step.done
                    ? "Task complete"
                    : isTimerRunning
                      ? "Pause 1-hour focus timer"
                      : isTimerActive
                        ? "Resume 1-hour focus timer"
                        : "Start 1-hour focus timer"
                }
              >
                {step.done && isStepTimer ? (
                  <>
                    <CheckCircle2 size={12} style={{ color: "#10b981" }} />
                    <strong style={{ color: "#10b981" }}>Done</strong>
                  </>
                ) : isTimerRunning ? (
                  <>
                    <span className="flow-timer-pulse" />
                    <Pause size={12} />
                    <strong>{timerTimeStr}</strong>
                  </>
                ) : isTimerActive ? (
                  <>
                    <Play size={12} />
                    <strong>{timerTimeStr}</strong>
                  </>
                ) : (
                  <>
                    <Timer size={13} />
                    <span>{flow?.is1HrWork ? "Start 1h" : "1h"}</span>
                  </>
                )}
              </button>
            </div>
          )}

          {editing && (
            <div className="flow-step-edit">
              {isEveryday && (
                <div className="flow-step-dates">
                  <label>
                    Start
                    <input
                      type="date"
                      className="text-input"
                      value={step.startDate || ""}
                      onChange={(e) =>
                        updateFlowStep(flow.id, step.id, {
                          startDate: e.target.value || null,
                        })
                      }
                      aria-label={`Start date for ${step.title}`}
                    />
                  </label>
                  <label>
                    End
                    <input
                      type="date"
                      className="text-input"
                      value={step.endDate || ""}
                      onChange={(e) => {
                        const newEnd = e.target.value || null;
                        const patch = { endDate: newEnd };
                        if (newEnd && step.startDate && newEnd < step.startDate) {
                          patch.startDate = newEnd;
                        }
                        updateFlowStep(flow.id, step.id, patch);
                      }}
                      aria-label={`End date for ${step.title}`}
                    />
                  </label>
                  <div className="flow-step-gap-label">
                    <span>Repeat</span>
                    <RepeatCadencePicker
                      gapDays={step.gapDays}
                      daysOfWeek={step.daysOfWeek}
                      onChange={({ gapDays, daysOfWeek }) => {
                        const patch = { gapDays, daysOfWeek };
                        if ((gapDays > 0 || (Array.isArray(daysOfWeek) && daysOfWeek.length > 0)) && !step.startDate) {
                          patch.startDate = todayKey();
                        }
                        updateFlowStep(flow.id, step.id, patch);
                      }}
                    />
                  </div>
                  {(() => {
                    const durationInfo = getStepDurationInfo(step, day);
                    if (!durationInfo) return null;
                    return (
                      <div
                        className="flow-step-dates-duration-badge"
                        title={durationInfo.tooltip}
                      >
                        <Calendar size={13} aria-hidden="true" />
                        <span>{durationInfo.label}</span>
                        {durationInfo.sub && (
                          <span className="flow-step-dates-duration-sub">({durationInfo.sub})</span>
                        )}
                      </div>
                    );
                  })()}
                </div>
              )}
              <div className="flow-step-edit-actions">
                {!isArchived && (
                  <>
                    <button
                      type="button"
                      className="icon-button"
                      disabled={visIndex === 0}
                      onClick={() =>
                        reorderFlowSteps(flow.id, visIndex, visIndex - 1, isEveryday ? activeCat : null)
                      }
                      aria-label="Move up"
                    >
                      <ArrowUp size={14} />
                    </button>
                    <button
                      type="button"
                      className="icon-button"
                      disabled={visIndex === activeVisibleSteps.length - 1}
                      onClick={() =>
                        reorderFlowSteps(flow.id, visIndex, visIndex + 1, isEveryday ? activeCat : null)
                      }
                      aria-label="Move down"
                    >
                      <ArrowDown size={14} />
                    </button>
                  </>
                )}
                <button
                  type="button"
                  className="icon-button icon-button-danger"
                  onClick={() =>
                    setGate({ type: "delete-step", stepId: step.id, title: step.title })
                  }
                  aria-label="Delete step"
                >
                  <Trash2 size={14} />
                </button>
              </div>
            </div>
          )}
        </div>
      </li>
    );
  }

  return (
    <div
      className="page narrow-page page-flow"
      style={{ "--flow-bg": themeBg, "--flow-ink": ink }}
    >
      <div className="workspace-topbar">
        <Link to="/app/flows" className="workspace-back">
          <ArrowLeft size={16} /> Flows
        </Link>

        {flowList.length > 1 && (
          <div className="workspace-switcher flow-switcher" ref={switchRef}>
            <button
              type="button"
              className="workspace-switcher-btn"
              aria-haspopup="listbox"
              aria-expanded={switchOpen}
              onClick={() => setSwitchOpen((v) => !v)}
            >
              Switch flow
              <ChevronDown size={15} aria-hidden="true" />
            </button>
            {switchOpen && (
              <ul className="workspace-switcher-menu" role="listbox" aria-label="Flows">
                {flowList.map((item) => {
                  const active = item.id === flowId;
                  return (
                    <li key={item.id} role="option" aria-selected={active}>
                      <button
                        type="button"
                        className={`workspace-switcher-item${active ? " is-active" : ""}`}
                        onClick={() => goFlow(item.id)}
                      >
                        <span
                          className="workspace-switcher-dot"
                          style={{ background: item.color }}
                          aria-hidden="true"
                        />
                        <span className="workspace-switcher-name">{item.name}</span>
                        {active && <Check size={14} aria-hidden="true" />}
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        )}
      </div>

      <header className="flow-page-head">
        <div>
          <p className="eyebrow">{is1HrFlow ? "1 Hr Work Focus" : isEveryday ? "Everyday" : "Follow Flow"}</p>
          {editing ? (
            <input
              className="flow-title-input"
              value={titleDraft}
              onChange={(e) => setTitleDraft(e.target.value)}
              onBlur={saveTitle}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  saveTitle();
                  e.currentTarget.blur();
                } else if (e.key === "Escape") {
                  setTitleDraft(flow.name);
                  e.currentTarget.blur();
                }
              }}
              maxLength={48}
              aria-label="Flow title"
              autoFocus
            />
          ) : (
            <h1>
              {flow.name}
              {is1HrFlow ? (
                <em className="flow-everyday-badge flow-1hr-badge">
                  <Timer size={12} /> 1 Hr Work
                </em>
              ) : (
                isEveryday && (
                  <em className="flow-everyday-badge">{everydayActive ? "Everyday" : "Ended"}</em>
                )
              )}
            </h1>
          )}
          <p>
            {isEveryday
              ? steps.length === 0
                ? "Add today’s steps. Optional start/end dates per step. Progress resets at 12:00 AM."
                : !everydayActive
                  ? `Everyday ended${flow.endDate ? ` · ${formatFriendly(flow.endDate)}` : ""}.`
                  : isViewingToday
                    ? prog.complete
                      ? "All steps done for today — report card lands after midnight."
                      : is1HrFlow
                        ? `${prog.done} of ${prog.total} today · unfinished shift forward at 12:00 AM · tick any step.`
                        : `${prog.done} of ${prog.total} today · resets at midnight${anyOrder ? " · tick any step" : ""}.`
                    : `Schedule for ${formatFriendly(day)} · ${prog.total} active step${prog.total === 1 ? "" : "s"} scheduled${anyOrder ? " · tick any step" : ""}.`
              : steps.length === 0
                ? "Add steps below. No dates — just the path."
                : prog.complete
                  ? "All steps complete."
                  : `${prog.done} of ${prog.total} complete · next unlocks after the current step.`}
            {isEveryday && !is1HrFlow && everydayActive && isViewingToday && (
              flow.startDate && flow.endDate
                ? ` Active ${formatFriendly(flow.startDate)} – ${formatFriendly(flow.endDate)}${calculateDayCount(flow.startDate, flow.endDate) ? ` (${calculateDayCount(flow.startDate, flow.endDate)} days total)` : ""}.`
                : flow.endDate
                  ? ` Ends ${formatFriendly(flow.endDate)}.`
                  : flow.startDate
                    ? ` Starts ${formatFriendly(flow.startDate)}.`
                    : ""
            )}
          </p>

          {isEveryday && (
            <div className="flow-meta-block">
              {editing ? (
                <>
                  {!is1HrFlow && (
                    <>
                      <div className="flow-dates-row" style={{ display: "flex", gap: "12px", flexWrap: "wrap", marginBottom: "12px" }}>
                        <label className="flow-end-date-field" style={{ flex: 1, minWidth: "140px" }}>
                          <span>Start date</span>
                          <input
                            className="text-input"
                            type="date"
                            value={startFlowDraft}
                            onChange={(e) => {
                              const val = e.target.value;
                              setStartFlowDraft(val);
                              if (!val) {
                                updateFollowFlow(flow.id, { startDate: null });
                              } else if (/^\d{4}-\d{2}-\d{2}$/.test(val)) {
                                if (endDraft && val > endDraft) {
                                  setEndDraft(val);
                                  updateFollowFlow(flow.id, { startDate: val, endDate: val });
                                } else {
                                  updateFollowFlow(flow.id, { startDate: val });
                                }
                              }
                            }}
                            onBlur={saveFlowStartDate}
                            aria-label="Everyday start date"
                          />
                          {startFlowDraft && (
                            <button
                              type="button"
                              className="flow-end-date-clear"
                              onClick={() => {
                                setStartFlowDraft("");
                                updateFollowFlow(flow.id, { startDate: null });
                              }}
                            >
                              Clear
                            </button>
                          )}
                        </label>
                        <label className="flow-end-date-field" style={{ flex: 1, minWidth: "140px" }}>
                          <span>End date</span>
                          <input
                            className="text-input"
                            type="date"
                            value={endDraft}
                            onChange={(e) => {
                              const newEnd = e.target.value;
                              setEndDraft(newEnd);
                              if (!newEnd) {
                                updateFollowFlow(flow.id, { endDate: null });
                              } else if (/^\d{4}-\d{2}-\d{2}$/.test(newEnd)) {
                                if (startFlowDraft && newEnd < startFlowDraft) {
                                  setStartFlowDraft(newEnd);
                                  updateFollowFlow(flow.id, { startDate: newEnd, endDate: newEnd });
                                } else {
                                  updateFollowFlow(flow.id, { endDate: newEnd });
                                }
                              }
                            }}
                            onBlur={saveEndDate}
                            aria-label="Everyday end date"
                          />
                          {endDraft && (
                            <button
                              type="button"
                              className="flow-end-date-clear"
                              onClick={() => {
                                setEndDraft("");
                                updateFollowFlow(flow.id, { endDate: null });
                              }}
                            >
                              Clear
                            </button>
                          )}
                        </label>
                      </div>

                      {startFlowDraft && endDraft && calculateDayCount(startFlowDraft, endDraft) ? (
                        <div
                          className="flow-dates-duration-badge"
                          style={{
                            display: "inline-flex",
                            alignItems: "center",
                            gap: "6px",
                            fontSize: "12px",
                            fontWeight: "600",
                            color: "var(--accent, #ea580c)",
                            background: "var(--accent-subtle, rgba(234, 88, 12, 0.08))",
                            padding: "5px 12px",
                            borderRadius: "8px",
                            alignSelf: "flex-start",
                            marginBottom: "12px",
                          }}
                        >
                          <Calendar size={13} aria-hidden="true" />
                          <span>
                            {calculateDayCount(startFlowDraft, endDraft) === 1
                              ? "1 day total"
                              : `${calculateDayCount(startFlowDraft, endDraft)} days total`}
                          </span>
                        </div>
                      ) : null}
                    </>
                  )}

                  <label className="flow-everyday-toggle">
                    <input
                      type="checkbox"
                      checked={anyOrder}
                      onChange={(e) => updateFollowFlow(flow.id, { anyOrder: e.target.checked })}
                    />
                    <span>
                      <strong>Tick any step</strong>
                      <small>Complete in any order — the list reorders as you tick.</small>
                    </span>
                  </label>
                  <div className="flow-label-field">
                    <span className="workspace-color-label">Labels</span>
                    {quickLabels.length === 0 ? (
                      <p className="flow-label-empty">
                        No labels yet — create them on a workspace Quick Tasks page.
                      </p>
                    ) : (
                      <div className="flow-label-pills" role="group" aria-label="Flow labels">
                        {quickLabels.map((label) => {
                          const selected = (flow.labelIds || []).includes(label.id);
                          return (
                            <button
                              key={label.id}
                              type="button"
                              className={`quick-label-pill${selected ? " is-selected" : ""}`}
                              style={{
                                "--label-bg": label.color,
                                "--label-ink": labelColorInk(label.color),
                              }}
                              onClick={() => toggleFlowLabel(label.id)}
                              aria-pressed={selected}
                            >
                              {label.name}
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                </>
              ) : (
                flowLabels.length > 0 && (
                  <div className="flow-card-labels">
                    {flowLabels.map((l) => (
                      <span
                        key={l.id}
                        className="quick-task-label-chip is-static"
                        style={{
                          "--label-bg": l.color,
                          "--label-ink": labelColorInk(l.color),
                        }}
                      >
                        {l.name}
                      </span>
                    ))}
                  </div>
                )
              )}
            </div>
          )}
        </div>
        <div className="flow-page-actions">
          <button
            type="button"
            className={`button button-secondary${editing ? " is-active" : ""}`}
            onClick={requestEdit}
          >
            {editing ? <X size={14} /> : <Pencil size={14} />}
            {editing ? "Done" : "Edit"}
          </button>
          <button
            type="button"
            className="flow-delete-link"
            onClick={() => setGate({ type: "delete-flow" })}
          >
            Delete flow
          </button>
        </div>
      </header>

      {isEveryday && !is1HrFlow && (
        <div className="flow-date-strip-section">
          <div className="flow-date-strip-meta">
            <span className="flow-date-strip-title">
              {isViewingToday
                ? "Everyday calendar (Pick a date to check tasks)"
                : `Previewing schedule: ${formatFriendly(day)}`}
            </span>
            {!isViewingToday && (
              <button
                type="button"
                className="button button-sm button-secondary flow-today-btn"
                onClick={() => setSelectedDate(todayKey())}
              >
                Jump to today
              </button>
            )}
          </div>
          <DateStrip
            selected={selectedDate}
            onSelect={setSelectedDate}
            counts={flowDayCounts}
            range={28}
            instantScroll
          />
        </div>
      )}

      {isEveryday && (
        <div className="flow-cat-block">
        <div className="flow-cat-tabs" role="tablist" aria-label="Flow categories">
          {categories.map((cat) => {
            const selected = cat.id === activeCat;
            const catDone = steps.filter(
              (s) =>
                stepCategoryId(s, flow) === cat.id &&
                (is1HrFlow ? is1HrStepActive(s) : isFlowStepActiveOnDay(s, day)) &&
                s.done
            ).length;
            const catTotal = steps.filter(
              (s) =>
                stepCategoryId(s, flow) === cat.id &&
                (is1HrFlow ? is1HrStepActive(s) : isFlowStepActiveOnDay(s, day))
            ).length;
            const catBg = flowColorValue(cat.color);
            const catInk = flowColorInk(cat.color);
            return (
              <button
                key={cat.id}
                type="button"
                role="tab"
                aria-selected={selected}
                className={`flow-cat-tab${selected ? " is-active" : ""}`}
                style={{
                  "--cat-bg": catBg,
                  "--cat-ink": catInk,
                  background: selected ? "#fff" : catBg,
                  color: catInk,
                }}
                onClick={() => setActiveCategoryId(cat.id)}
              >
                {editing && selected ? (
                  <input
                    className="flow-cat-rename"
                    defaultValue={cat.name}
                    maxLength={32}
                    aria-label="Category name"
                    onClick={(e) => e.stopPropagation()}
                    onBlur={(e) => {
                      const next = e.target.value.trim();
                      if (next && next !== cat.name) renameFlowCategory(flow.id, cat.id, next);
                    }}
                  />
                ) : (
                  <span>{cat.name}</span>
                )}
                {catTotal > 0 && catDone === catTotal && (
                  <span className="flow-cat-winner" title="Winner — this tab is complete today">
                    <Trophy size={13} aria-hidden="true" />
                  </span>
                )}
                {catTotal > 0 && !(catDone === catTotal) && (() => {
                  const catSteps = steps.filter(
                    (s) =>
                      stepCategoryId(s, flow) === cat.id &&
                      (is1HrFlow ? is1HrStepActive(s) : isFlowStepActiveOnDay(s, day))
                  );
                  const mSteps = catSteps.filter(isStepMandatory);
                  if (mSteps.length > 0 && mSteps.every((s) => s.done)) {
                    return (
                      <span className="flow-cat-star-done" title="All mandatory tasks complete in this tab!">
                        <Star size={12} fill="#eab308" color="#ca8a04" aria-hidden="true" />
                      </span>
                    );
                  }
                  return null;
                })()}
                {catTotal > 0 && (
                  <em>
                    {catDone}/{catTotal}
                  </em>
                )}
              </button>
            );
          })}
          {editing && addingCat ? (
            <form
              className="flow-cat-add-form"
              onSubmit={(e) => {
                e.preventDefault();
                const created = addFlowCategory(flow.id, catDraft, catColorId);
                if (created?.id) {
                  setActiveCategoryId(created.id);
                  setCatDraft("");
                  setAddingCat(false);
                }
              }}
            >
              <input
                className="flow-cat-rename"
                value={catDraft}
                onChange={(e) => setCatDraft(e.target.value)}
                placeholder="Category name"
                maxLength={32}
                autoFocus
                aria-label="New category name"
              />
              <button type="submit" className="icon-button" disabled={!catDraft.trim()} aria-label="Save category">
                <Check size={14} />
              </button>
              <button
                type="button"
                className="icon-button"
                onClick={() => {
                  setAddingCat(false);
                  setCatDraft("");
                }}
                aria-label="Cancel"
              >
                <X size={14} />
              </button>
            </form>
          ) : (
            <>
              {allFlowArchivedSteps.length > 0 && (
                <button
                  type="button"
                  className={`flow-cat-tab flow-cat-tab-archived${isArchivedTab ? " is-active" : ""}`}
                  style={isArchivedTab ? { background: "#334155", color: "#f8fafc" } : undefined}
                  onClick={() => {
                    setActiveCategoryId((prev) =>
                      prev === "archived" ? (categories[0]?.id || DEFAULT_FLOW_CATEGORY_ID) : "archived"
                    );
                  }}
                  title="View all past ended steps"
                >
                  <Archive size={13} aria-hidden="true" />
                  <span>Archived</span>
                  <em>{allFlowArchivedSteps.length}</em>
                </button>
              )}
              <button
                type="button"
                className="flow-cat-add"
                onClick={() => {
                if (!editing) {
                  setGate({ type: "edit" });
                  return;
                }
                setCatColorId(nextFlowCategoryColor(categories));
                setAddingCat(true);
              }}
              aria-label="Add category"
            >
              <Plus size={16} />
            </button>
            </>
          )}
          {editing && categories.length > 1 && activeCat && (
            <button
              type="button"
              className="flow-cat-delete"
              onClick={() => {
                const cat = categories.find((c) => c.id === activeCat);
                setGate({
                  type: "delete-category",
                  categoryId: activeCat,
                  title: cat?.name || "",
                });
              }}
            >
              Delete tab
            </button>
          )}
        </div>
        {editing && addingCat && (
          <CategoryColorRow
            label="Tab color"
            value={catColorId}
            onChange={setCatColorId}
          />
        )}
        {editing && !addingCat && activeCat && (
          <CategoryColorRow
            label="Tab color"
            value={categories.find((c) => c.id === activeCat)?.color}
            onChange={(id) => setFlowCategoryColor(flow.id, activeCat, id)}
          />
        )}
        </div>
      )}

      {isEveryday && activeCatMeta && (() => {
        const catProg = flowProgressInCategory(flow, activeCat, day);
        if (catProg.complete) {
          return (
            <p className="flow-winner-banner">
              <Trophy size={16} aria-hidden="true" />
              <span>Winner — {activeCatMeta.name} is complete today</span>
            </p>
          );
        }
        if (
          catProg.grading?.hasMandatory &&
          !catProg.grading.mandatoryFailed &&
          catProg.grading.mandatoryDone === catProg.grading.mandatoryTotal &&
          catProg.grading.mandatoryTotal > 0
        ) {
          return (
            <p className="flow-mandatory-pass-banner">
              <Star size={15} fill="#eab308" color="#ca8a04" aria-hidden="true" />
              <span>
                <strong>Priorities done!</strong> All mandatory starred tasks complete in {activeCatMeta.name} (Passing grade secured). Complete remaining tasks for bonus marks!
              </span>
            </p>
          );
        }
        return null;
      })()}

      {is1HrFlow && (() => {
        const shiftedSteps = activeVisibleSteps.filter(
          (s) => !s.done && formatCarriedFromLabel(s, day, pausedTaskTimers?.[s.id])
        );
        if (shiftedSteps.length === 0) return null;
        const subLabel = formatCarriedFromSubtext(shiftedSteps[0], day, pausedTaskTimers?.[shiftedSteps[0].id]);
        return (
          <div className="flow-shifted-banner" role="status">
            <CornerDownRight size={15} aria-hidden="true" />
            <span>
              <strong>
                {shiftedSteps.length} unfinished {shiftedSteps.length === 1 ? "task" : "tasks"} shifted from {subLabel || "previous day"}
              </strong>
              {" "}— paused timers &amp; progress preserved
            </span>
          </div>
        );
      })()}

      {/* Bulk Date Changer in Edit Mode (Image 1) */}
      {editing && isEveryday && !is1HrFlow && visibleSteps.length > 0 && (
        <div className="flow-bulk-date-bar">
          <div className="flow-bulk-date-left">
            <label className="flow-bulk-select-all" title="Select all steps in this category">
              <input
                type="checkbox"
                checked={visibleSteps.length > 0 && selectedStepIds.size === visibleSteps.length}
                onChange={toggleSelectAll}
                aria-label="Select all steps"
              />
              <span>Select all</span>
            </label>
            <span className="flow-bulk-count">
              {selectedStepIds.size} of {visibleSteps.length} selected
            </span>
            {batchFeedback && (
              <span className="flow-bulk-feedback">{batchFeedback}</span>
            )}
          </div>

          <div className="flow-bulk-date-inputs">
            <label className="flow-bulk-input-group">
              <span>Start</span>
              <input
                type="date"
                className="text-input text-input-sm"
                value={batchStartDate}
                onChange={(e) => setBatchStartDate(e.target.value)}
                aria-label="Batch start date"
              />
            </label>
            <label className="flow-bulk-input-group">
              <span>End</span>
              <input
                type="date"
                className="text-input text-input-sm"
                value={batchEndDate}
                onChange={(e) => {
                  const newEnd = e.target.value;
                  setBatchEndDate(newEnd);
                  if (newEnd && batchStartDate && newEnd < batchStartDate) {
                    setBatchStartDate(newEnd);
                  }
                }}
                aria-label="Batch end date"
              />
            </label>
            <div className="flow-bulk-input-group">
              <span>Repeat</span>
              <RepeatCadencePicker
                size="sm"
                allowKeepCurrent
                isKeepCurrent={batchCadence.isKeepCurrent}
                gapDays={batchCadence.gapDays}
                daysOfWeek={batchCadence.daysOfWeek}
                onChange={({ gapDays, daysOfWeek, isKeepCurrent }) => {
                  setBatchCadence({ gapDays, daysOfWeek, isKeepCurrent: Boolean(isKeepCurrent) });
                }}
              />
            </div>
            <button
              type="button"
              className="button button-sm button-primary"
              disabled={
                selectedStepIds.size === 0 ||
                (!batchStartDate && !batchEndDate && batchCadence.isKeepCurrent)
              }
              onClick={handleApplyBatchDates}
            >
              Apply to {selectedStepIds.size ? `${selectedStepIds.size} selected` : "selected"}
            </button>
            <button
              type="button"
              className="button button-sm button-secondary"
              disabled={selectedStepIds.size === 0}
              onClick={handleClearBatchDates}
              title="Remove dates & cadence from selected steps"
            >
              Clear dates
            </button>
            <button
              type="button"
              className="button button-sm button-secondary"
              disabled={selectedStepIds.size === 0}
              onClick={() => handleBatchMandatory(true)}
              title="Mark selected steps as Mandatory (⭐)"
            >
              <Star size={12} fill="#eab308" color="#ca8a04" />
              <span>Star</span>
            </button>
            <button
              type="button"
              className="button button-sm button-secondary"
              disabled={selectedStepIds.size === 0}
              onClick={() => handleBatchMandatory(false)}
              title="Remove star from selected steps"
            >
              <Star size={12} fill="none" color="var(--muted, #94a3b8)" />
              <span>Unstar</span>
            </button>
          </div>
        </div>
      )}

      <ol className="flow-stepper" aria-label="Flow steps">
        {activeVisibleSteps.map((step, visIndex) => renderStepItem(step, visIndex, isArchivedTab))}
      </ol>

      {activeVisibleSteps.length === 0 && !editing && (
        <div className="flow-steps-empty">
          {is1HrFlow ? (
            <div className="flow-1hr-empty-content">
              <strong>Plan today’s 1-hour focus sprints</strong>
              <p>Type your tasks below, or tap previous tasks from the suggestions tray.</p>
            </div>
          ) : isArchivedTab ? (
            <p>No archived steps in this flow yet.</p>
          ) : archivedSteps.length > 0 ? (
            <p>All steps in this tab have ended and moved to Archived.</p>
          ) : (
            <p>{isEveryday ? "No steps in this tab — add one below." : "No steps yet — add the first one below."}</p>
          )}
        </div>
      )}

      {/* Archived Section for Ended Steps (Image 2) */}
      {isEveryday && !is1HrFlow && (
        <div className="flow-archived-container">
          <button
            type="button"
            className="flow-archived-toggle"
            onClick={() => setArchivedOpen((v) => !v)}
            aria-expanded={archivedOpen}
          >
            <div className="flow-archived-toggle-left">
              <Archive size={15} />
              <strong>Archived ({allFlowArchivedSteps.length})</strong>
              <span className="flow-archived-hint">
                {allFlowArchivedSteps.length === 0
                  ? "Past ended steps automatically move here"
                  : `${allFlowArchivedSteps.length} past ended ${allFlowArchivedSteps.length === 1 ? "step" : "steps"}`}
              </span>
            </div>
            <ChevronDown
              size={15}
              className={`flow-archived-chevron${archivedOpen ? " is-open" : ""}`}
            />
          </button>

          {archivedOpen && (
            allFlowArchivedSteps.length === 0 ? (
              <div className="flow-archived-empty">
                <p>No archived steps yet.</p>
                <small>Steps whose End Date has passed automatically move here so your active stepper stays clean.</small>
              </div>
            ) : (
              <ol className="flow-stepper flow-stepper-archived">
                {allFlowArchivedSteps.map((step, idx) => renderStepItem(step, idx, true))}
              </ol>
            )
          )}
        </div>
      )}

      {isEveryday && !everydayActive ? (
        <div
          className="flow-ended-notice"
          style={{
            padding: "16px 20px",
            borderRadius: "12px",
            border: "1px dashed var(--border-color, #e2e8f0)",
            background: "var(--bg-muted, rgba(0, 0, 0, 0.02))",
            color: "var(--text-muted, #64748b)",
            fontSize: "13px",
            textAlign: "center",
            marginTop: "20px",
          }}
        >
          <span>This everyday flow ended{flow.endDate ? ` on ${formatFriendly(flow.endDate)}` : ""}. To add new steps, edit or extend the flow’s end date.</span>
        </div>
      ) : isArchivedTab ? (
        <div
          className="flow-ended-notice"
          style={{
            padding: "14px 18px",
            borderRadius: "12px",
            border: "1px dashed var(--border-color, #e2e8f0)",
            background: "var(--bg-muted, rgba(0, 0, 0, 0.02))",
            color: "var(--text-muted, #64748b)",
            fontSize: "13px",
            textAlign: "center",
            marginTop: "20px",
          }}
        >
          <span>Archived tab is read-only. Switch to an active category tab to add steps.</span>
        </div>
      ) : (
        <div className="flow-add-block">
          <div className="flow-add-row">
            <input
              className="text-input"
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  submitStep();
                }
              }}
              placeholder={is1HrFlow ? "Add a 1-hour focus task…" : "Add a step…"}
              maxLength={120}
              aria-label="Add a step"
            />
            <button
              type="button"
              className="button button-primary"
              disabled={!draft.trim()}
              onClick={submitStep}
            >
              Add
            </button>
          </div>
          {isEveryday && !is1HrFlow && (
            <div className="flow-add-dates">
              <label>
                Start <span className="flow-field-optional">(optional)</span>
                <input
                  type="date"
                  className="text-input"
                  value={startDraft}
                  onChange={(e) => setStartDraft(e.target.value)}
                  aria-label="Step start date"
                />
              </label>
              <label>
                End <span className="flow-field-optional">(optional)</span>
                <input
                  type="date"
                  className="text-input"
                  value={endStepDraft}
                  onChange={(e) => {
                    const newEnd = e.target.value;
                    setEndStepDraft(newEnd);
                    if (newEnd && startDraft && newEnd < startDraft) {
                      setStartDraft(newEnd);
                    }
                  }}
                  aria-label="Step end date"
                />
              </label>

              <div className="flow-add-gap-label">
                <span>Repeat</span>
                <RepeatCadencePicker
                  gapDays={gapDraft}
                  daysOfWeek={daysOfWeekDraft}
                  onChange={({ gapDays, daysOfWeek }) => {
                    setGapDraft(gapDays);
                    setDaysOfWeekDraft(daysOfWeek);
                    if ((gapDays > 0 || (Array.isArray(daysOfWeek) && daysOfWeek.length > 0)) && !startDraft) {
                      setStartDraft(todayKey());
                    }
                  }}
                />
              </div>

              <button
                type="button"
                className={`flow-mandatory-toggle-btn${mandatoryDraft ? " is-active" : ""}`}
                onClick={() => {
                  setMandatoryDraft((v) => !v);
                  if (soundEnabled) playTickSound();
                }}
                title={
                  mandatoryDraft
                    ? "Mandatory (Starred) — Must complete on active day to pass. Click to make optional."
                    : "Star as Mandatory (⭐) — Incomplete mandatory tasks result in Fail (F) on report card."
                }
              >
                <Star
                  size={13}
                  fill={mandatoryDraft ? "#eab308" : "none"}
                  color={mandatoryDraft ? "#ca8a04" : "currentColor"}
                />
                <span>{mandatoryDraft ? "⭐ Starred (Mandatory)" : "Star as mandatory"}</span>
              </button>

              {previousStepDates && (
                <button
                  type="button"
                  className="flow-same-dates-btn"
                  onClick={() => {
                    setStartDraft(previousStepDates.startDate || "");
                    setEndStepDraft(previousStepDates.endDate || "");
                    setGapDraft(previousStepDates.gapDays || 0);
                    setDaysOfWeekDraft(previousStepDates.daysOfWeek || null);
                    if (soundEnabled) playTickSound();
                  }}
                  title={
                    previousStepDates.startDate && previousStepDates.endDate
                      ? `Apply: ${formatFriendly(previousStepDates.startDate)} – ${formatFriendly(previousStepDates.endDate)}${previousStepDates.gapDays > 0 || (previousStepDates.daysOfWeek && previousStepDates.daysOfWeek.length > 0) ? ` (${getStepCadenceLabel(previousStepDates)})` : ""}`
                      : previousStepDates.gapDays > 0 || (previousStepDates.daysOfWeek && previousStepDates.daysOfWeek.length > 0)
                        ? `Apply: ${getStepCadenceLabel(previousStepDates)}`
                        : "Apply previous task dates"
                  }
                >
                  <RotateCcw size={12} />
                  <span>Same as before</span>
                </button>
              )}

              {(startDraft || endStepDraft || gapDraft > 0 || (Array.isArray(daysOfWeekDraft) && daysOfWeekDraft.length > 0)) && (
                <button
                  type="button"
                  className="flow-clear-dates-btn"
                  onClick={() => {
                    setStartDraft("");
                    setEndStepDraft("");
                    setGapDraft(0);
                    setDaysOfWeekDraft(null);
                  }}
                  title="Clear dates & cadence"
                >
                  Clear
                </button>
              )}

              {startDraft && endStepDraft && calculateDayCount(startDraft, endStepDraft) ? (
                <div
                  className="flow-dates-duration-badge"
                  style={{
                    display: "inline-flex",
                    alignItems: "center",
                    gap: "6px",
                    fontSize: "12px",
                    fontWeight: "600",
                    color: "var(--accent, #ea580c)",
                    background: "var(--accent-subtle, rgba(234, 88, 12, 0.08))",
                    padding: "4px 10px",
                    borderRadius: "8px",
                    height: "38px",
                  }}
                >
                  <Calendar size={13} aria-hidden="true" />
                  <span>
                    {calculateDayCount(startDraft, endStepDraft) === 1
                      ? "1 day"
                      : `${calculateDayCount(startDraft, endStepDraft)} days`}
                  </span>
                </div>
              ) : null}
            </div>
          )}
          {is1HrFlow && suggestions.length > 0 && (
            <div className="flow-suggestions-tray">
              <div className="flow-suggestions-head">
                <span className="flow-suggestions-label">
                  <Sparkles size={13} className="flow-suggestions-icon" />
                  Previous 1-hour tasks (tap to add for today):
                </span>
                {visibleSteps.length > 0 && (
                  <button
                    type="button"
                    className="flow-fresh-btn"
                    onClick={() => setGate({ type: "reset-1hr-today" })}
                    title="Protected: start fresh today (requires One Password confirmation)"
                  >
                    <RotateCcw size={12} />
                    <span>Start fresh today</span>
                    <Lock size={10} className="flow-fresh-lock-icon" />
                  </button>
                )}
              </div>
              <div className="flow-suggestions-chips">
                {suggestions.map((title) => {
                  const isAdded = visibleSteps.some((s) => s.title.toLowerCase() === title.toLowerCase());
                  return (
                    <button
                      key={title}
                      type="button"
                      className={`flow-suggestion-chip${isAdded ? " is-added" : ""}`}
                      disabled={isAdded}
                      onClick={() => {
                        addFlowStep(flow.id, title, { categoryId: activeCat });
                        if (soundEnabled) playTickSound();
                      }}
                      title={isAdded ? "Already added today" : `Add "${title}" to today`}
                    >
                      <span className="flow-suggestion-plus">{isAdded ? "✓" : "+"}</span>
                      <span className="flow-suggestion-title">{title}</span>
                      <span
                        className="flow-suggestion-remove"
                        role="button"
                        tabIndex={0}
                        aria-label={`Remove suggestion ${title}`}
                        onClick={(e) => {
                          e.stopPropagation();
                          remove1HrTaskSuggestion(flow.id, title);
                        }}
                        title="Remove from suggestions"
                      >
                        ×
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      )}

      {isEveryday && !is1HrFlow && <EverydayMiniCalendar flow={flow} />}

      <OnePasswordGate
        open={Boolean(gate)}
        title={gateTitle}
        description={gateDescription}
        onClose={() => setGate(null)}
        onConfirm={runGateConfirm}
      />
    </div>
  );
}
