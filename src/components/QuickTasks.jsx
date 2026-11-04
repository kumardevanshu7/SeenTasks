import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowUpRight, CalendarDays, CalendarRange, CalendarSearch, Check, CheckSquare, ChevronDown, ChevronRight, CircleAlert, Clock, Cloud, FileText, Filter, GitBranch, History, ListTree, Moon, Plus, Sunrise, Tag, Trash2, X } from "lucide-react";
import { useTaskStore } from "../store/useTaskStore";
import OnePasswordGate from "./OnePasswordGate";
import CreateLabelModal from "./CreateLabelModal";
import MoodTrackerModal from "./MoodTrackerModal";
import { DEFAULT_WORKSPACE_ID, labelColorInk, workspaceColorInk } from "../lib/quickTaskService";
import { flowColorInk, isEverydayActive, isFlowStepActiveOnDay, isFlowStepUnlocked } from "../lib/flowService";
import { addDaysToKey, formatDateTime, formatDuration, formatDelayDays, formatFriendly, formatMonthDay, delayedCompletionMessage, isBeforeToday, taskDelayDays, todayKey, toKey } from "../lib/date";
import { playTickSound, triggerConfetti } from "../lib/audioConfetti";
import { isMoodWindowOpen } from "../lib/moodService";
import { BASELINE_CLEARED_AT } from "../lib/appStateService";

function getUpcomingWeekend(baseKey) {
  const d = new Date(baseKey);
  const day = d.getDay(); // 0 is Sunday, 6 is Saturday
  const daysUntilSat = (6 - day + 7) % 7 || 7;
  return addDaysToKey(baseKey, daysUntilSat);
}

function getUpcomingMonday(baseKey) {
  const d = new Date(baseKey);
  const day = d.getDay();
  const daysUntilMon = (1 - day + 7) % 7 || 7;
  return addDaysToKey(baseKey, daysUntilMon);
}

const LABEL_DRAG_TYPE = "application/x-seentasks-label";

function taskMatchesFilter(task, filterId, quickLabels = []) {
  if (!filterId) return true;
  const labelIds = Array.isArray(task.labelIds)
    ? task.labelIds.filter(Boolean).map(String)
    : task.labelId
      ? [String(task.labelId)]
      : [];
  if (filterId === "__none__") {
    return labelIds.length === 0;
  }
  if (labelIds.includes(String(filterId))) return true;

  const targetLabel = (quickLabels || []).find((l) => l.id === filterId);
  const targetName = (targetLabel?.name || filterId).toLowerCase().trim();

  return labelIds.some((id) => {
    if (id.toLowerCase().trim() === targetName) return true;
    const matchObj = (quickLabels || []).find((l) => l.id === id);
    if (matchObj?.name?.toLowerCase().trim() === targetName) return true;
    return false;
  });
}

/** Build Quick Tasks mirror rows from active Everyday flow steps. */
function buildEverydayMirrors(followFlows, activeDate, dayNow, quickTasks = []) {
  const isPast = isBeforeToday(activeDate);
  const flows = (followFlows || []).filter((f) => {
    if (isPast) {
      return (f.reports || []).some((r) => r.dateKey === activeDate) || isEverydayActive(f, activeDate);
    }
    return isEverydayActive(f, activeDate) && (f.dayKey || dayNow) === activeDate;
  });

  const items = [];
  flows.forEach((flow) => {
    const report = (flow.reports || []).find((r) => r.dateKey === activeDate);
    const steps = flow.steps || [];
    steps.forEach((step, index) => {
      if (!isFlowStepActiveOnDay(step, activeDate)) return;
      let isDone = false;
      if (isPast) {
        if (report) {
          if (report.pct === 100 || report.grade === "A+" || (report.total > 0 && report.done >= report.total)) {
            isDone = true;
          } else if (step.completedAt && toKey(step.completedAt) === activeDate) {
            isDone = true;
          } else if (report.done > 0 && index < report.done) {
            isDone = true;
          } else {
            isDone = false;
          }
        } else {
          isDone = Boolean(step.completedAt && toKey(step.completedAt) === activeDate);
        }
      } else {
        isDone = Boolean(step.done);
      }

      // Check if quickTasks has a matching completed record for this flow step on this date
      const mirrorKey = `flow:${flow.id}:${step.id}`;
      const qtMatch = (quickTasks || []).find((q) => q.id === mirrorKey && q.dateKey === activeDate);
      if (qtMatch?.done) {
        isDone = true;
      }

      const unlocked = isFlowStepUnlocked(steps, index, activeDate, true, {
        anyOrder: Boolean(flow.anyOrder),
        categoryId: step.categoryId,
      });
      items.push({
        id: mirrorKey,
        title: step.title,
        done: isDone,
        dateKey: activeDate,
        labelIds: Array.isArray(flow.labelIds) ? flow.labelIds : [],
        createdAt: flow.createdAt || null,
        completedAt: isDone ? (step.completedAt || activeDate) : null,
        dueDate: step.endDate || null,
        flowLocked: !isPast && !unlocked && !isDone,
        flowRef: {
          id: flow.id,
          name: flow.name,
          color: flow.color,
        },
      });
    });
  });
  return items;
}

function getTaskTargetDate(t) {
  return t.dueDate && String(t.dueDate).trim()
    ? String(t.dueDate).trim()
    : t.dateKey && String(t.dateKey).trim()
      ? String(t.dateKey).trim()
      : "9999-99-99";
}

function sortDayItems(items) {
  const byTargetDate = (a, b) => {
    const dateA = getTaskTargetDate(a);
    const dateB = getTaskTargetDate(b);
    if (dateA !== dateB) {
      return dateA.localeCompare(dateB);
    }
    // Secondary: earlier created first
    return (a.createdAt || "").localeCompare(b.createdAt || "");
  };

  const byCompleted = (a, b) => {
    const timeA = a.completedAt || a.createdAt || "";
    const timeB = b.completedAt || b.createdAt || "";
    return timeB.localeCompare(timeA); // recently completed first
  };

  return [
    ...items.filter((t) => !t.done).sort(byTargetDate),
    ...items.filter((t) => t.done).sort(byCompleted),
  ];
}

/** Finished after midnight (no due) or after the due day. */
function isRecoveredQuickTask(item) {
  if (!item?.done || !item.completedAt) return false;
  return taskDelayDays(item) > 0;
}

function belongsToDayDone(item, activeDate) {
  if (!item?.done) return false;
  const compKey = item.completedAt ? toKey(item.completedAt) : (item.dateKey || item.dueDate);
  return compKey === activeDate;
}

function taskWorkspaceId(task) {
  return task.workspaceId || DEFAULT_WORKSPACE_ID;
}

/**
 * Not completed:
 * - no dueDate → after 12:00 AM on the day after dateKey
 * - with dueDate → only after the due day ends (never before due)
 */
function belongsInNotCompleted(task) {
  if (task?.done) return false;
  if (!task?.dateKey || !isBeforeToday(task.dateKey)) return false;
  if (task.dueDate && !isBeforeToday(task.dueDate)) return false;
  return true;
}

/** Past-day open task still waiting on a future/today due date — stays in Today. */
function isDueCarry(task) {
  if (task?.done || !task?.dateKey || !task?.dueDate) return false;
  return isBeforeToday(task.dateKey) && !isBeforeToday(task.dueDate);
}

function filterDayOpen(tasks, { activeDate, dayHasEnded, viewingToday }) {
  return sortDayItems(
    tasks.filter((t) => {
      if (t.done) return false;

      // On historical closed past days, unfinished tasks belong in "Not completed", not in open list
      if (dayHasEnded) return false;

      // 1. If viewing today:
      if (viewingToday) {
        if (t.dateKey === activeDate) return true;
        if (t.dueDate && t.dueDate === activeDate) return true;
        if (isDueCarry(t)) return true;
        return false;
      }

      // 2. If viewing a future date (activeDate > today):
      // Only tasks scheduled for this date or due on this date
      return t.dateKey === activeDate || t.dueDate === activeDate;
    })
  );
}

function filterDayDone(tasks, activeDate) {
  return sortDayItems(tasks.filter((t) => belongsToDayDone(t, activeDate)));
}

function filterNotCompleted(tasks, { viewingToday, dayHasEnded, activeDate }) {
  if (viewingToday) {
    return tasks
      .filter((t) => belongsInNotCompleted(t))
      .sort((a, b) => {
        if (a.dateKey === b.dateKey) return a.createdAt < b.createdAt ? 1 : -1;
        return a.dateKey < b.dateKey ? 1 : -1;
      });
  }
  if (dayHasEnded) {
    return sortDayItems(
      tasks.filter((t) => t.dateKey === activeDate && belongsInNotCompleted(t))
    );
  }
  return [];
}

function SnoozeMenu({ onSnooze, onClose, activeDate }) {
  const tomorrow = addDaysToKey(activeDate || todayKey(), 1);
  const weekend = getUpcomingWeekend(activeDate || todayKey());
  const nextWeek = getUpcomingMonday(activeDate || todayKey());
  const menuRef = useRef(null);
  const [showCustom, setShowCustom] = useState(false);

  useEffect(() => {
    function handleClickOutside(e) {
      if (menuRef.current && !menuRef.current.contains(e.target)) {
        onClose?.();
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    document.addEventListener("touchstart", handleClickOutside);
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
      document.removeEventListener("touchstart", handleClickOutside);
    };
  }, [onClose]);

  return (
    <div ref={menuRef} className="quick-task-snooze-menu" onClick={(e) => e.stopPropagation()}>
      <div className="quick-task-snooze-head">
        <Clock size={12} />
        <span>Reschedule</span>
      </div>
      <button
        type="button"
        className="quick-task-snooze-opt"
        onClick={() => onSnooze(tomorrow)}
      >
        <div className="snooze-opt-title">
          <Sunrise size={13} className="snooze-opt-icon" />
          <span>Tomorrow</span>
        </div>
        <small>{formatFriendly(tomorrow)}</small>
      </button>
      <button
        type="button"
        className="quick-task-snooze-opt"
        onClick={() => onSnooze(weekend)}
      >
        <div className="snooze-opt-title">
          <CalendarDays size={13} className="snooze-opt-icon" />
          <span>This Weekend</span>
        </div>
        <small>{formatFriendly(weekend)}</small>
      </button>
      <button
        type="button"
        className="quick-task-snooze-opt"
        onClick={() => onSnooze(nextWeek)}
      >
        <div className="snooze-opt-title">
          <CalendarRange size={13} className="snooze-opt-icon" />
          <span>Next Week</span>
        </div>
        <small>{formatFriendly(nextWeek)}</small>
      </button>
      {showCustom ? (
        <div className="quick-task-snooze-opt snooze-custom-date-row">
          <div className="snooze-opt-title">
            <CalendarSearch size={13} className="snooze-opt-icon" />
            <span>Pick a date</span>
          </div>
          <input
            type="date"
            className="snooze-custom-input"
            min={todayKey()}
            autoFocus
            onChange={(e) => {
              if (e.target.value) {
                onSnooze(e.target.value);
                onClose?.();
              }
            }}
          />
        </div>
      ) : (
        <button
          type="button"
          className="quick-task-snooze-opt"
          onClick={() => setShowCustom(true)}
        >
          <div className="snooze-opt-title">
            <CalendarSearch size={13} className="snooze-opt-icon" />
            <span>Custom Date</span>
          </div>
          <small>Pick any day</small>
        </button>
      )}
    </div>
  );
}

function QuickTaskRow({
  item,
  labels = [],
  workspaceRef = null,
  flowRef = null,
  wsColor = null,
  wsInk = null,
  hideMirrorChip = false,
  missed = false,
  dropReady = false,
  isDropTarget = false,
  selectMode = false,
  isSelected = false,
  onToggleSelect = null,
  onToggle,
  onRequestDelete,
  onClearLabel,
  onDragOverRow,
  onDragLeaveRow,
  onDropLabel,
  onSnooze,
  onAddSubtask,
  onToggleSubtask,
  onDeleteSubtask,
}) {
  const [snoozeOpen, setSnoozeOpen] = useState(false);
  const [subtasksOpen, setSubtasksOpen] = useState(false);
  const [newSubText, setNewSubText] = useState("");
  const subtasks = Array.isArray(item.subtasks) ? item.subtasks : [];
  const doneSubCount = subtasks.filter((s) => s.done).length;
  const totalSubCount = subtasks.length;
  const isMirror = Boolean(workspaceRef || flowRef);
  const mirrorRef = flowRef || workspaceRef;
  const recovered = !isMirror && isRecoveredQuickTask(item);
  const delayDays = isMirror ? 0 : taskDelayDays(item);
  const delayLabel = formatDelayDays(delayDays);
  const delayNote =
    recovered && delayDays > 0 ? delayedCompletionMessage(delayDays) : "";
  const started = formatDateTime(item.createdAt);
  const ended = item.done ? formatDateTime(item.completedAt) : null;
  const duration = item.done ? formatDuration(item.createdAt, item.completedAt) : "";
  const stamp = formatMonthDay(item.dateKey);
  const dueOverdue = Boolean(item.dueDate && !item.done && isBeforeToday(item.dueDate));
  const dueToday = Boolean(item.dueDate && !item.done && item.dueDate === todayKey());
  const mirrorHref = flowRef
    ? `/app/flows/${flowRef.id}`
    : workspaceRef
      ? `/app/workspace/${workspaceRef.id}`
      : null;
  const mirrorInk = mirrorRef
    ? flowRef
    : workspaceRef
      ? workspaceColorInk(workspaceRef.color)
      : null;
  const mirrorChipLabel = flowRef ? flowRef.name : workspaceRef?.name;
  const gotoLabel = flowRef ? "Go to flow" : "Go to workspace";
  const openHint = flowRef
    ? item.flowLocked
      ? "Locked in flow sequence"
      : "Open in Everyday flow"
    : "Open in workspace";
  const missedHint = item.dueDate
    ? "Left open past the due date"
    : "Left open past midnight";

  return (
    <li
      className={`quick-task-row${item.done ? " quick-task-done" : ""}${missed ? " quick-task-missed" : ""}${recovered ? " quick-task-recovered" : ""}${isMirror ? " quick-task-mirror" : ""}${dropReady ? " quick-task-drop-ready" : ""}${isDropTarget ? " quick-task-drop-target" : ""}${selectMode && !isMirror ? " is-selectable" : ""}${isSelected ? " is-selected" : ""}`}
      onClick={selectMode && !isMirror ? () => onToggleSelect?.(item.id) : undefined}
      onDragOver={isMirror || selectMode ? undefined : (e) => onDragOverRow?.(e, item.id)}
      onDragLeave={isMirror || selectMode ? undefined : () => onDragLeaveRow?.(item.id)}
      onDrop={isMirror || selectMode ? undefined : (e) => onDropLabel?.(e, item.id)}
    >
      <div className="quick-task-rail">
        {selectMode && !isMirror ? (
          <button
            type="button"
            className={`quick-task-select-box${isSelected ? " is-selected" : ""}`}
            onClick={(e) => {
              e.stopPropagation();
              onToggleSelect?.(item.id);
            }}
            aria-label={isSelected ? "Deselect task" : "Select task"}
            aria-pressed={isSelected}
          >
            {isSelected && <Check size={12} strokeWidth={2.6} />}
          </button>
        ) : isMirror ? (
          <span
            className={`quick-task-check quick-task-check-locked${item.done ? " is-done" : ""}`}
            style={
              mirrorRef
                ? {
                    "--ws-color": mirrorRef.color,
                    "--ws-ink": mirrorInk,
                    "--ws-check-ink": mirrorInk,
                  }
                : undefined
            }
            aria-hidden="true"
            title={flowRef ? "Complete this in its Everyday flow" : "Complete this in its workspace"}
          >
            {item.done && (
              <svg className="quick-task-tick" viewBox="0 0 12 12" aria-hidden="true">
                <path
                  d="M2.4 6.2 L4.9 8.7 L9.6 3.4"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            )}
          </span>
        ) : (
          <button
            type="button"
            className="quick-task-check"
            onClick={() => onToggle(item.id)}
            aria-label={item.done ? "Mark as not done" : "Mark as done"}
            aria-pressed={item.done}
            style={wsInk ? { "--ws-check-ink": wsInk } : undefined}
          >
            {item.done && (
              <svg className="quick-task-tick" viewBox="0 0 12 12" aria-hidden="true">
                <path
                  d="M2.4 6.2 L4.9 8.7 L9.6 3.4"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="1.9"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            )}
          </button>
        )}
      </div>

      {(missed || recovered) && (
        <div className="quick-task-stamp">
          <span>{stamp.month}</span>
          <strong>{stamp.day}</strong>
        </div>
      )}

      <div className="quick-task-body">
        <div className="quick-task-title-row">
          {mirrorRef && !hideMirrorChip && (
            <span
              className="quick-task-workspace-chip"
              style={{
                "--ws-color": mirrorRef.color,
                "--ws-ink": mirrorInk,
              }}
            >
              {mirrorChipLabel}
            </span>
          )}
          {labels.length > 0 && !isMirror && (
            <>
              {labels.map((l) => (
                <button
                  key={l.id}
                  type="button"
                  className="quick-task-label-chip"
                  style={{
                    "--label-bg": l.color,
                    "--label-ink": labelColorInk(l.color),
                  }}
                  onClick={() => onClearLabel?.(item.id, l.id)}
                  title="Click to remove label"
                >
                  {l.name}
                  <X size={10} aria-hidden="true" />
                </button>
              ))}
            </>
          )}
          {labels.length > 0 && isMirror && (
            <>
              {labels.map((l) => (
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
            </>
          )}
          <span className="quick-task-title">{item.title}</span>
          {item.description && (
            <Link
              to={`/app/task/${item.id}`}
              className="quick-task-desc-pill"
              title="Has page notes & description. Click to open page."
              onClick={(e) => e.stopPropagation()}
            >
              <FileText size={10} aria-hidden="true" />
              <span>Notes</span>
            </Link>
          )}
          {delayLabel && (missed || recovered) && (
            <span className="quick-task-delay-badge" title={delayNote || undefined}>
              Delayed · {delayLabel}
            </span>
          )}
          {item.dueDate && (
            <span
              className={`quick-task-due${item.done ? " is-completed" : dueOverdue ? " is-overdue" : dueToday ? " is-due-today" : ""}`}
            >
              <CalendarDays size={11} aria-hidden="true" />
              {item.done
                ? `Due ${formatFriendly(item.dueDate)}`
                : flowRef
                  ? dueToday
                    ? "Ends today · "
                    : dueOverdue
                      ? "Ended · "
                      : "Until "
                  : dueOverdue
                    ? "Overdue · "
                    : dueToday
                      ? "Due today · "
                      : "Due "}
              {!item.done && formatFriendly(item.dueDate)}
            </span>
          )}
          {totalSubCount > 0 && (
            <button
              type="button"
              className={`quick-task-sub-badge${doneSubCount === totalSubCount ? " is-complete" : ""}`}
              onClick={(e) => {
                e.stopPropagation();
                setSubtasksOpen((cur) => !cur);
              }}
              title="Toggle micro-steps checklist"
            >
              <CheckSquare size={10} />
              <span>{doneSubCount}/{totalSubCount} steps</span>
              <span className="quick-task-sub-arrow">{subtasksOpen ? "▲" : "▼"}</span>
            </button>
          )}
          {item.googleTaskId && (
            <span className="quick-task-cloud-badge" title="Synced with Google Tasks & Calendar">
              <Cloud size={10} />
            </span>
          )}
        </div>
        {item.description && (
          <p className="quick-task-desc-snippet" title={item.description}>
            {item.description}
          </p>
        )}
        <div className="quick-task-times">
          {started && <span>Started {started}</span>}
          {ended ? (
            <span>
              {item.dueDate && item.completedAt && toKey(item.completedAt) !== item.dueDate
                ? `Done on ${formatFriendly(toKey(item.completedAt))}`
                : `Ended ${ended}`}
            </span>
          ) : missed ? (
            <span>{missedHint}</span>
          ) : isMirror ? (
            <span>{openHint}</span>
          ) : (
            <span>In progress</span>
          )}
          {duration && <span>{duration} total</span>}
        </div>
        {delayNote && <p className="quick-task-delay-note">{delayNote}</p>}

        {subtasksOpen && !isMirror && (
          <div className="quick-task-subtasks-wrap" onClick={(e) => e.stopPropagation()}>
            {subtasks.length > 0 && (
              <ul className="quick-task-subtasks-list">
                {subtasks.map((st) => (
                  <li key={st.id} className={`quick-task-sub-item${st.done ? " is-done" : ""}`}>
                    <button
                      type="button"
                      className={`quick-task-sub-check${st.done ? " is-checked" : ""}`}
                      onClick={() => onToggleSubtask?.(item.id, st.id)}
                      aria-label={st.done ? "Mark step not done" : "Mark step done"}
                    >
                      {st.done && <Check size={10} strokeWidth={3} />}
                    </button>
                    <span className="quick-task-sub-text">{st.text}</span>
                    <button
                      type="button"
                      className="quick-task-sub-del"
                      onClick={() => onDeleteSubtask?.(item.id, st.id)}
                      title="Delete step"
                    >
                      <X size={11} />
                    </button>
                  </li>
                ))}
              </ul>
            )}
            <div className="quick-task-sub-input-row">
              <input
                type="text"
                className="quick-task-sub-input"
                placeholder="Add micro-step (press Enter)..."
                value={newSubText}
                onChange={(e) => setNewSubText(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === "Enter" && newSubText.trim()) {
                    e.preventDefault();
                    onAddSubtask?.(item.id, newSubText.trim());
                    setNewSubText("");
                  }
                }}
              />
              {newSubText.trim() && (
                <button
                  type="button"
                  className="quick-task-sub-add-btn"
                  onClick={() => {
                    if (newSubText.trim()) {
                      onAddSubtask?.(item.id, newSubText.trim());
                      setNewSubText("");
                    }
                  }}
                >
                  Add
                </button>
              )}
            </div>
          </div>
        )}
      </div>

      {isMirror ? (
        !hideMirrorChip ? (
          flowRef ? (
            <Link
              to={mirrorHref}
              className="quick-task-goto"
              style={
                mirrorRef
                  ? {
                      "--ws-color": mirrorRef.color,
                      "--ws-ink": mirrorInk,
                    }
                  : undefined
              }
            >
              {gotoLabel}
              <ArrowUpRight size={13} aria-hidden="true" />
            </Link>
          ) : (
            <div className="quick-task-row-actions">
              <Link
                to={`/app/task/${item.id}`}
                className="quick-task-goto quick-task-goto-page"
                title="Go to task page & description"
              >
                <span>Go to page</span>
                <ArrowUpRight size={13} aria-hidden="true" />
              </Link>
            </div>
          )
        ) : null
      ) : (
        <div className="quick-task-row-actions">
          <Link
            to={`/app/task/${item.id}`}
            className="quick-task-goto quick-task-goto-page"
            title="Go to task page & description"
          >
            <span>Go to page</span>
            <ArrowUpRight size={13} aria-hidden="true" />
          </Link>
          {!item.done && (
            <>
              <button
                type="button"
                className={`quick-task-action-btn${subtasksOpen ? " is-active" : ""}`}
                onClick={() => setSubtasksOpen((cur) => !cur)}
                title={subtasksOpen ? "Hide micro-steps" : "Add or view micro-steps"}
                aria-label="Micro-steps"
              >
                <ListTree size={13} />
              </button>
              <div className="quick-task-snooze-wrap">
                <button
                  type="button"
                  className={`quick-task-action-btn${snoozeOpen ? " is-active" : ""}`}
                  onClick={() => setSnoozeOpen((cur) => !cur)}
                  title="Reschedule task"
                  aria-label="Reschedule task"
                >
                  <Clock size={13} />
                </button>
                {snoozeOpen && (
                  <SnoozeMenu
                    activeDate={item.dateKey}
                    onSnooze={(newDate) => {
                      setSnoozeOpen(false);
                      onSnooze?.(item.id, newDate);
                    }}
                    onClose={() => setSnoozeOpen(false)}
                  />
                )}
              </div>
            </>
          )}
          <button
            type="button"
            className="quick-task-delete"
            onClick={() => onRequestDelete({ type: "one", id: item.id, title: item.title })}
            aria-label={`Delete ${item.title}`}
          >
            <Trash2 size={14} />
          </button>
        </div>
      )}
    </li>
  );
}

/** Checklist for one workspace (Personal on home, or a dedicated workspace page). */
export default function QuickTasks({ dateKey, workspaceId = DEFAULT_WORKSPACE_ID, onOpenLogs = null }) {
  const [draft, setDraft] = useState("");
  const [dueDraft, setDueDraft] = useState("");
  const [labelDraft, setLabelDraft] = useState("");
  const [descDraft, setDescDraft] = useState("");
  const [showDesc, setShowDesc] = useState(false);
  const [filterLabelId, setFilterLabelId] = useState(null);
  const [labelModalOpen, setLabelModalOpen] = useState(false);
  const [draggingLabel, setDraggingLabel] = useState(false);
  const [dropTargetId, setDropTargetId] = useState(null);
  const [dayNow, setDayNow] = useState(todayKey);
  const [deleteRequest, setDeleteRequest] = useState(null);
  const [lastUsedMeta, setLastUsedMeta] = useState(null);
  const inputRef = useRef(null);
  const lastTapRef = useRef({ time: 0, id: null });
  const lastDoubleActionRef = useRef(0);
  const [moodModalOpen, setMoodModalOpen] = useState(false);
  const quickTasks = useTaskStore((s) => s.quickTasks);
  const quickLabels = useTaskStore((s) => s.quickLabels);
  const quickWorkspaces = useTaskStore((s) => s.quickWorkspaces);
  const followFlows = useTaskStore((s) => s.followFlows);
  const dataClearedAt = useTaskStore((s) => s.dataClearedAt) || 0;
  const rollEverydayFlows = useTaskStore((s) => s.rollEverydayFlows);
  const addQuickTask = useTaskStore((s) => s.addQuickTask);
  const addQuickLabel = useTaskStore((s) => s.addQuickLabel);
  const deleteQuickLabel = useTaskStore((s) => s.deleteQuickLabel);
  const toggleQuickTask = useTaskStore((s) => s.toggleQuickTask);
  const snoozeQuickTask = useTaskStore((s) => s.snoozeQuickTask);
  const soundEnabled = useTaskStore((s) => s.soundEnabled);
  const addQuickTaskLabel = useTaskStore((s) => s.addQuickTaskLabel);
  const removeQuickTaskLabel = useTaskStore((s) => s.removeQuickTaskLabel);
  const clearQuickTaskLabels = useTaskStore((s) => s.clearQuickTaskLabels);
  const deleteQuickTask = useTaskStore((s) => s.deleteQuickTask);
  const addSubtask = useTaskStore((s) => s.addSubtask);
  const toggleSubtask = useTaskStore((s) => s.toggleSubtask);
  const deleteSubtask = useTaskStore((s) => s.deleteSubtask);

  function handleAddSubtask(taskId, text) {
    addSubtask(taskId, text);
    if (soundEnabled) playTickSound();
  }

  function handleToggleSubtask(taskId, subtaskId) {
    toggleSubtask(taskId, subtaskId);
    if (soundEnabled) playTickSound();
  }

  function handleDeleteSubtask(taskId, subtaskId) {
    deleteSubtask(taskId, subtaskId);
  }

  const spaceId = workspaceId || DEFAULT_WORKSPACE_ID;
  const isWorkspace = spaceId !== DEFAULT_WORKSPACE_ID;
  const showWorkspaceMirrors = !isWorkspace;
  const showFlowMirrors = !isWorkspace;

  const labelsById = useMemo(() => {
    const map = {};
    (quickLabels || []).forEach((l) => {
      map[l.id] = l;
    });
    return map;
  }, [quickLabels]);

  const workspacesById = useMemo(() => {
    const map = {};
    (quickWorkspaces || []).forEach((w) => {
      map[w.id] = w;
    });
    return map;
  }, [quickWorkspaces]);

  const activeFilterObj = useMemo(() => {
    if (!filterLabelId) return null;
    if (filterLabelId === "__none__") return { id: "__none__", name: "None (Unlabeled)", color: null };
    return labelsById[filterLabelId] || (quickLabels || []).find((l) => l.id === filterLabelId || l.name === filterLabelId) || { id: filterLabelId, name: "Label", color: null };
  }, [filterLabelId, labelsById, quickLabels]);

  const completedWithThisLabel = useMemo(() => {
    if (!filterLabelId || filterLabelId === "__none__") return 0;
    return (quickTasks || []).filter((t) => {
      if (!t.done || t.flowRef) return false;
      const ws = t.workspaceId || DEFAULT_WORKSPACE_ID;
      if (ws !== spaceId) return false;
      const ids = Array.isArray(t.labelIds) && t.labelIds.length > 0
        ? t.labelIds.filter(Boolean).map(String)
        : t.labelId
          ? [String(t.labelId)]
          : [];
      return ids.includes(String(filterLabelId));
    }).length;
  }, [quickTasks, filterLabelId, spaceId]);

  useEffect(() => {
    function onFocusInput() {
      inputRef.current?.focus();
    }
    window.addEventListener("focus-quick-task-input", onFocusInput);
    return () => window.removeEventListener("focus-quick-task-input", onFocusInput);
  }, []);

  useEffect(() => {
    const tick = () => {
      setDayNow(todayKey());
      if (showFlowMirrors) rollEverydayFlows();
    };
    tick();
    const id = window.setInterval(tick, 30_000);
    const onFocus = () => tick();
    window.addEventListener("focus", onFocus);
    document.addEventListener("visibilitychange", onFocus);
    return () => {
      window.clearInterval(id);
      window.removeEventListener("focus", onFocus);
      document.removeEventListener("visibilitychange", onFocus);
    };
  }, [rollEverydayFlows, showFlowMirrors]);

  const scoped = useMemo(
    () => quickTasks.filter((t) => taskWorkspaceId(t) === spaceId),
    [quickTasks, spaceId]
  );

  const foreign = useMemo(
    () =>
      showWorkspaceMirrors
        ? quickTasks.filter((t) => taskWorkspaceId(t) !== DEFAULT_WORKSPACE_ID)
        : [],
    [quickTasks, showWorkspaceMirrors]
  );

  const activeDate = dateKey || dayNow;
  const viewingToday = activeDate === dayNow;
  const dayHasEnded = isBeforeToday(activeDate);
  const dayOpts = { activeDate, dayHasEnded, viewingToday };

  const effectiveCut = Math.max(dataClearedAt || 0, BASELINE_CLEARED_AT);
  const cutDateKey = toKey(new Date(effectiveCut));
  const isWiped = Boolean(cutDateKey && activeDate < cutDateKey);

  const dayOpen = useMemo(
    () => (isWiped ? [] : filterDayOpen(scoped, dayOpts)),
    [scoped, dayOpts, isWiped]
  );

  const dayDone = useMemo(
    () => (isWiped ? [] : filterDayDone(scoped, activeDate)),
    [scoped, activeDate, isWiped]
  );

  const notCompleted = useMemo(
    () => (isWiped ? [] : filterNotCompleted(scoped, dayOpts)),
    [scoped, dayOpts, isWiped]
  );

  const mirrorOpen = useMemo(
    () => (isWiped ? [] : filterDayOpen(foreign, dayOpts)),
    [foreign, dayOpts, isWiped]
  );

  const mirrorDone = useMemo(
    () => (isWiped ? [] : filterDayDone(foreign, activeDate)),
    [foreign, activeDate, isWiped]
  );

  const mirrorMissed = useMemo(
    () => (isWiped ? [] : filterNotCompleted(foreign, dayOpts)),
    [foreign, dayOpts, isWiped]
  );

  const rawFlowMirrors = useMemo(
    () => (showFlowMirrors && !isWiped ? buildEverydayMirrors(followFlows, activeDate, dayNow, quickTasks) : []),
    [showFlowMirrors, followFlows, activeDate, dayNow, quickTasks, isWiped]
  );

  const filteredDayOpen = useMemo(
    () => (filterLabelId ? dayOpen.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : dayOpen),
    [dayOpen, filterLabelId, quickLabels]
  );

  const filteredDayDone = useMemo(
    () => (filterLabelId ? dayDone.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : dayDone),
    [dayDone, filterLabelId, quickLabels]
  );

  const filteredNotCompleted = useMemo(
    () => (filterLabelId ? notCompleted.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : notCompleted),
    [notCompleted, filterLabelId, quickLabels]
  );

  const filteredMirrorOpen = useMemo(
    () => (filterLabelId ? mirrorOpen.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : mirrorOpen),
    [mirrorOpen, filterLabelId, quickLabels]
  );

  const filteredMirrorDone = useMemo(
    () => (filterLabelId ? mirrorDone.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : mirrorDone),
    [mirrorDone, filterLabelId, quickLabels]
  );

  const filteredMirrorMissed = useMemo(
    () => (filterLabelId ? mirrorMissed.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : mirrorMissed),
    [mirrorMissed, filterLabelId, quickLabels]
  );

  const filteredFlowMirrors = useMemo(
    () => (filterLabelId ? rawFlowMirrors.filter((t) => taskMatchesFilter(t, filterLabelId, quickLabels)) : rawFlowMirrors),
    [rawFlowMirrors, filterLabelId, quickLabels]
  );

  const [collapsedFlows, setCollapsedFlows] = useState({});

  const flowGroups = useMemo(() => {
    const map = {};
    (filteredFlowMirrors || []).forEach((item) => {
      const fid = item.flowRef?.id || "other";
      if (!map[fid]) {
        map[fid] = {
          flowRef: item.flowRef,
          items: [],
        };
      }
      map[fid].items.push(item);
    });
    return Object.values(map);
  }, [filteredFlowMirrors]);

  function toggleFlowCollapse(flowId) {
    setCollapsedFlows((cur) => ({
      ...cur,
      [flowId]: !cur[flowId],
    }));
  }

  const allDisplayTasks = useMemo(() => {
    const combined = showWorkspaceMirrors
      ? [...filteredDayOpen, ...filteredMirrorOpen, ...filteredDayDone, ...filteredMirrorDone]
      : [...filteredDayOpen, ...filteredDayDone];
    const seenIds = new Set();
    const deduped = [];
    combined.forEach((t) => {
      if (!t?.id || seenIds.has(t.id)) return;
      seenIds.add(t.id);
      deduped.push(t);
    });
    return sortDayItems(deduped);
  }, [filteredDayOpen, filteredMirrorOpen, filteredDayDone, filteredMirrorDone, showWorkspaceMirrors]);

  const displayList = [...allDisplayTasks, ...filteredFlowMirrors];
  const missedList = showWorkspaceMirrors
    ? [...filteredNotCompleted, ...filteredMirrorMissed]
    : filteredNotCompleted;
  const canAdd = !dayHasEnded || viewingToday;

  // Unfiltered list of all tasks for this day to compute per-label item counts
  const allDayTasksUnfiltered = useMemo(() => {
    const combined = showWorkspaceMirrors
      ? [...dayOpen, ...mirrorOpen, ...dayDone, ...mirrorDone, ...notCompleted, ...mirrorMissed, ...rawFlowMirrors]
      : [...dayOpen, ...dayDone, ...notCompleted, ...rawFlowMirrors];
    return combined;
  }, [dayOpen, mirrorOpen, dayDone, mirrorDone, notCompleted, mirrorMissed, rawFlowMirrors, showWorkspaceMirrors]);

  const labelCounts = useMemo(() => {
    const counts = { __all__: allDayTasksUnfiltered.length, __none__: 0 };
    (allDayTasksUnfiltered || []).forEach((t) => {
      const labelIds = Array.isArray(t.labelIds)
        ? t.labelIds.filter(Boolean).map(String)
        : t.labelId
          ? [String(t.labelId)]
          : [];
      if (labelIds.length === 0) {
        counts.__none__ = (counts.__none__ || 0) + 1;
      } else {
        labelIds.forEach((id) => {
          counts[id] = (counts[id] || 0) + 1;
          const match = (quickLabels || []).find((l) => l.id === id || l.name === id);
          if (match) {
            counts[match.id] = (counts[match.id] || 0);
          }
        });
      }
    });
    return counts;
  }, [allDayTasksUnfiltered, quickLabels]);

  const [selectMode, setSelectMode] = useState(false);
  const [selectedTaskIds, setSelectedTaskIds] = useState(() => new Set());

  // Deletable task IDs in active view (regular tasks & workspace tasks, not everyday flow template steps)
  const deletableTaskIds = useMemo(() => {
    const list = [...allDisplayTasks, ...missedList]
      .filter((t) => !t.flowRef)
      .map((t) => t.id);
    return Array.from(new Set(list));
  }, [allDisplayTasks, missedList]);

  function toggleSelectMode() {
    setSelectMode((cur) => {
      if (cur) {
        setSelectedTaskIds(new Set());
        return false;
      }
      return true;
    });
  }

  function toggleTaskSelection(taskId) {
    setSelectedTaskIds((prev) => {
      const next = new Set(prev);
      if (next.has(taskId)) next.delete(taskId);
      else next.add(taskId);
      return next;
    });
  }

  function handleSelectAll() {
    if (selectedTaskIds.size === deletableTaskIds.length) {
      setSelectedTaskIds(new Set());
    } else {
      setSelectedTaskIds(new Set(deletableTaskIds));
    }
  }

  function requestBatchDelete() {
    if (selectedTaskIds.size === 0) return;
    setDeleteRequest({
      type: "batch",
      ids: Array.from(selectedTaskIds),
      count: selectedTaskIds.size,
    });
  }

  function workspaceRefFor(item) {
    if (!showWorkspaceMirrors) return null;
    const id = taskWorkspaceId(item);
    if (id === DEFAULT_WORKSPACE_ID) return null;
    const ws = workspacesById[id];
    if (!ws) return { id, name: "Workspace", color: "#c9dff3" };
    return { id: ws.id, name: ws.name, color: ws.color };
  }

  function handleLabelClick(labelId) {
    if (labelId === "__none__") {
      setFilterLabelId((cur) => (cur === "__none__" ? null : "__none__"));
      setLabelDraft("");
      return;
    }
    setFilterLabelId((cur) => (cur === labelId ? null : labelId));
    setLabelDraft((cur) => (cur === labelId ? "" : labelId));
  }

  function handleLabelDoubleClick(labelId) {
    handleLabelClick(labelId);
  }

  const prevMeta = useMemo(() => {
    if (lastUsedMeta && (lastUsedMeta.dueDate || lastUsedMeta.labelId)) {
      return lastUsedMeta;
    }
    const list = (quickTasks || []).filter((t) => !t.flowRef);
    const inWs = list.filter(
      (t) => !workspaceId || workspaceId === DEFAULT_WORKSPACE_ID || t.workspaceId === workspaceId
    );
    const pool = inWs.length > 0 ? inWs : list;
    const sorted = [...pool].sort((a, b) => (b.createdAt || "").localeCompare(a.createdAt || ""));
    const found = sorted.find(
      (t) =>
        (t.dueDate && String(t.dueDate).trim()) ||
        t.labelId ||
        (Array.isArray(t.labelIds) && t.labelIds.length > 0)
    );
    if (!found) return null;
    return {
      dueDate: found.dueDate && String(found.dueDate).trim() ? String(found.dueDate).trim() : "",
      labelId: (Array.isArray(found.labelIds) && found.labelIds[0]) || found.labelId || "",
    };
  }, [lastUsedMeta, quickTasks, workspaceId]);

  const prevLabel = useMemo(() => {
    if (!prevMeta?.labelId) return null;
    return labelsById[prevMeta.labelId] || null;
  }, [prevMeta, labelsById]);

  const prevTooltip = useMemo(() => {
    if (!prevMeta) return "";
    const parts = [];
    if (prevMeta.dueDate) parts.push(`Date: ${prevMeta.dueDate}`);
    if (prevLabel?.name) parts.push(`Label: ${prevLabel.name}`);
    return parts.join(" · ");
  }, [prevMeta, prevLabel]);

  const isPrevApplied = Boolean(
    prevMeta &&
      (prevMeta.dueDate ? dueDraft === prevMeta.dueDate : !dueDraft) &&
      (prevMeta.labelId ? (labelDraft === prevMeta.labelId || filterLabelId === prevMeta.labelId) : !labelDraft) &&
      (dueDraft || labelDraft || (prevMeta.labelId && filterLabelId === prevMeta.labelId))
  );

  function handleUsePrevious() {
    if (!prevMeta) return;
    if (isPrevApplied) {
      setDueDraft("");
      setLabelDraft("");
    } else {
      if (prevMeta.dueDate) setDueDraft(prevMeta.dueDate);
      if (prevMeta.labelId) setLabelDraft(prevMeta.labelId);
    }
    inputRef.current?.focus();
  }

  function submit() {
    if (!canAdd) return;
    const target = viewingToday || !dayHasEnded ? activeDate : dayNow;
    const chosenLabel = labelDraft || (filterLabelId && filterLabelId !== "__none__" ? filterLabelId : null);
    const added = addQuickTask({
      title: draft,
      dateKey: target,
      workspaceId: spaceId,
      dueDate: dueDraft ? dueDraft : null,
      labelId: chosenLabel,
      description: descDraft.trim(),
    });
    if (added) {
      if (dueDraft || chosenLabel) {
        setLastUsedMeta({
          dueDate: dueDraft || "",
          labelId: chosenLabel || "",
        });
      }
      setDraft("");
      setDueDraft("");
      setLabelDraft("");
      setDescDraft("");
      setShowDesc(false);
    }
  }

  function onKeyDown(e) {
    if ((e.altKey || e.metaKey) && (e.key === "p" || e.key === "P")) {
      e.preventDefault();
      handleUsePrevious();
      return;
    }
    if (e.key === "Enter") {
      e.preventDefault();
      submit();
    } else if (e.key === "Escape") {
      setDraft("");
      setDueDraft("");
      setLabelDraft("");
      setDescDraft("");
      setShowDesc(false);
    }
  }

  function handleComposerDescKeyDown(e) {
    if (e.key === " ") {
      const textarea = e.currentTarget;
      const start = textarea.selectionStart;
      const end = textarea.selectionEnd;
      if (start === end) {
        const val = textarea.value;
        const lineStart = val.lastIndexOf("\n", start - 1) + 1;
        const lineBeforeCursor = val.substring(lineStart, start);
        if (/^(\s*)([-*])$/.test(lineBeforeCursor)) {
          e.preventDefault();
          const match = lineBeforeCursor.match(/^(\s*)([-*])$/);
          const indent = match[1];
          const nextVal = val.substring(0, lineStart) + `${indent}• ` + val.substring(start);
          setDescDraft(nextVal);
          setTimeout(() => {
            textarea.focus();
            const newPos = lineStart + indent.length + 2;
            textarea.setSelectionRange(newPos, newPos);
          }, 10);
        }
      }
    } else if (e.key === "Enter" && !e.shiftKey) {
      const textarea = e.currentTarget;
      const start = textarea.selectionStart;
      const end = textarea.selectionEnd;
      if (start === end) {
        const val = textarea.value;
        const lineStart = val.lastIndexOf("\n", start - 1) + 1;
        let lineEnd = val.indexOf("\n", start);
        if (lineEnd === -1) lineEnd = val.length;
        const lineBeforeCursor = val.substring(lineStart, start);
        const bulletMatch = lineBeforeCursor.match(/^(\s*)(•|[-*])\s+(.*)$/);
        if (bulletMatch) {
          e.preventDefault();
          const indent = bulletMatch[1];
          const content = bulletMatch[3];
          if (!content.trim()) {
            const nextVal = val.substring(0, lineStart) + "\n" + val.substring(lineEnd);
            setDescDraft(nextVal);
            setTimeout(() => {
              textarea.focus();
              textarea.setSelectionRange(lineStart, lineStart);
            }, 10);
          } else {
            const nextVal = val.substring(0, start) + `\n${indent}• ` + val.substring(start);
            setDescDraft(nextVal);
            setTimeout(() => {
              textarea.focus();
              const newPos = start + indent.length + 3;
              textarea.setSelectionRange(newPos, newPos);
            }, 10);
          }
        }
      }
    }
  }

  function runDelete(request) {
    if (!request) return;
    if (request.type === "clear") {
      filteredDayDone.forEach((t) => deleteQuickTask(t.id));
    } else if (request.type === "batch" && Array.isArray(request.ids)) {
      request.ids.forEach((id) => deleteQuickTask(id));
      setSelectedTaskIds(new Set());
      setSelectMode(false);
    } else if (request.type === "label" && request.id) {
      deleteQuickLabel(request.id);
      if (filterLabelId === request.id) setFilterLabelId(null);
    } else if (request.type === "clear-label" && request.taskId) {
      if (request.labelId) removeQuickTaskLabel(request.taskId, request.labelId);
      else clearQuickTaskLabels(request.taskId);
    } else if (request.id) {
      deleteQuickTask(request.id);
    }
    setDeleteRequest(null);
  }

  function requestRemoveLabelFromTask(taskId, labelId) {
    const task = quickTasks.find((t) => t.id === taskId);
    const label = labelsById[labelId];
    setDeleteRequest({
      type: "clear-label",
      taskId,
      labelId,
      title: label?.name || task?.title || "label",
    });
  }

  function requestClearTaskLabels(taskId) {
    const task = quickTasks.find((t) => t.id === taskId);
    setDeleteRequest({
      type: "clear-label",
      taskId,
      title: task?.title || "task",
    });
  }

  function handleCreateLabel({ name, color }) {
    const created = addQuickLabel({ name, color });
    setLabelModalOpen(false);
    if (created?.id) setLabelDraft(created.id);
  }

  function readDroppedLabelId(e) {
    return (
      e.dataTransfer.getData(LABEL_DRAG_TYPE) ||
      e.dataTransfer.getData("text/plain") ||
      ""
    ).trim();
  }

  function onLabelDragStart(e, labelId) {
    e.dataTransfer.setData(LABEL_DRAG_TYPE, labelId);
    e.dataTransfer.setData("text/plain", labelId);
    e.dataTransfer.effectAllowed = "copy";
    setDraggingLabel(true);
    setDropTargetId(null);
  }

  function onLabelDragEnd() {
    setDraggingLabel(false);
    setDropTargetId(null);
  }

  function onDragOverRow(e, taskId) {
    if (!draggingLabel && ![...e.dataTransfer.types].includes(LABEL_DRAG_TYPE) && ![...e.dataTransfer.types].includes("text/plain")) {
      return;
    }
    e.preventDefault();
    e.dataTransfer.dropEffect = "copy";
    setDropTargetId(taskId);
  }

  function onDragLeaveRow(taskId) {
    setDropTargetId((cur) => (cur === taskId ? null : cur));
  }

  function onDropLabel(e, taskId) {
    e.preventDefault();
    const labelId = readDroppedLabelId(e);
    setDraggingLabel(false);
    setDropTargetId(null);
    if (!labelId || labelId === "__none__") {
      if (labelId === "__none__") requestClearTaskLabels(taskId);
      return;
    }
    addQuickTaskLabel(taskId, labelId);
  }

  function handleToggle(id) {
    setDraggingLabel(false);
    setDropTargetId(null);
    const task = quickTasks.find((t) => t.id === id);
    const willBeDone = !task?.done;
    toggleQuickTask(id);
    if (willBeDone) {
      if (soundEnabled) playTickSound();
      triggerConfetti();
    }
  }

  function handleSnooze(id, newDate) {
    snoozeQuickTask(id, newDate);
    if (soundEnabled) playTickSound();
  }

  const rowDragProps = isWorkspace
    ? {
        dropReady: draggingLabel,
        onDragOverRow,
        onDragLeaveRow,
        onDropLabel,
        onClearLabel: requestRemoveLabelFromTask,
      }
    : {};

  return (
    <div className="quick-tasks-stack">
      <section className="quick-tasks" aria-label="Quick tasks for the day">
        <div className="quick-section-head">
          <div className="quick-section-title-wrap">
            <h2>{viewingToday ? "Today" : formatFriendly(activeDate)}</h2>
            <div className="quick-head-tools">
              {deletableTaskIds.length > 0 && (
                <button
                  type="button"
                  className={`quick-head-tool-btn${selectMode ? " is-active" : ""}`}
                  onClick={toggleSelectMode}
                  title={selectMode ? "Exit selection mode" : "Select multiple tasks to delete"}
                >
                  <CheckSquare size={14} />
                  <span>{selectMode ? "Done" : "Select"}</span>
                  {selectedTaskIds.size > 0 && (
                    <em className="quick-select-count-badge">{selectedTaskIds.size}</em>
                  )}
                </button>
              )}
              <button
                type="button"
                className="quick-head-tool-btn"
                onClick={() => setMoodModalOpen(true)}
                title="Daily Mood & Expression Reflection (Open 7:00 PM – 11:59 PM)"
              >
                <Moon size={14} />
                <span>Nightly mood</span>
                {isMoodWindowOpen() && <span className="quick-tool-live-dot" title="Window is Live!" />}
              </button>
            </div>
          </div>
          <p>
            {dayHasEnded
              ? "This day has closed. Unfinished items sit in Not completed."
              : isWorkspace
                ? "Tasks in this workspace only. Drag a label onto any task · Double-tap label to filter."
                : "Your everyday checklist. Workspace and Everyday flow steps show here too."}
          </p>
        </div>

        <div className="quick-tasks-panel">
          {canAdd && (
            <div className="quick-tasks-composer">
              <div className="quick-tasks-input-row">
                <span className="quick-tasks-input-mark" aria-hidden="true" />
                <input
                  ref={inputRef}
                  className="quick-tasks-input"
                  type="text"
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                  onKeyDown={onKeyDown}
                  placeholder="Add a quick task"
                  aria-label="Add a quick task"
                  maxLength={200}
                />
                <label className={`quick-tasks-due-inline${dueDraft ? " has-date" : ""}`}>
                  <CalendarDays size={14} aria-hidden="true" />
                  <input
                    type="date"
                    className="quick-tasks-due-input"
                    value={dueDraft}
                    min={dayNow}
                    onChange={(e) => setDueDraft(e.target.value)}
                    aria-label="Optional expected deadline"
                    title="Expected deadline (optional)"
                  />
                  {dueDraft && (
                    <button
                      type="button"
                      className="quick-tasks-due-clear"
                      onClick={(e) => {
                        e.preventDefault();
                        setDueDraft("");
                      }}
                      aria-label="Clear deadline"
                    >
                      <X size={12} />
                    </button>
                  )}
                </label>
                <button
                  type="button"
                  className={`quick-tasks-desc-toggle${descDraft ? " has-desc" : ""}${showDesc ? " is-active" : ""}`}
                  onClick={() => setShowDesc((v) => !v)}
                  title={showDesc ? "Hide description field" : "Add description / notes (optional)"}
                  aria-label="Toggle description field"
                >
                  <FileText size={14} aria-hidden="true" />
                  {descDraft && <span className="quick-tasks-desc-dot" />}
                </button>
                {draft.trim() && prevMeta && (
                  <button
                    type="button"
                    className={`quick-tasks-use-prev${isPrevApplied ? " is-applied" : ""}`}
                    onClick={handleUsePrevious}
                    title={prevTooltip ? `Use previous (${prevTooltip}) · Alt+P` : "Use previous date & label · Alt+P"}
                    aria-label="Use previous date and label"
                  >
                    {isPrevApplied ? (
                      <Check size={12} aria-hidden="true" />
                    ) : (
                      <History size={12} aria-hidden="true" />
                    )}
                    {prevLabel?.color && (
                      <span
                        className="quick-tasks-prev-dot"
                        style={{ backgroundColor: prevLabel.color }}
                        aria-hidden="true"
                      />
                    )}
                    <span>{isPrevApplied ? "Previous used" : "Use previous"}</span>
                  </button>
                )}
                {draft.trim() && (
                  <button type="button" className="quick-tasks-add" onClick={submit}>
                    Add
                  </button>
                )}
              </div>

              {showDesc && (
                <div className="quick-tasks-desc-row">
                  <textarea
                    className="quick-tasks-desc-input"
                    placeholder="Add task description or details (optional — what is this, how to do it...)"
                    value={descDraft}
                    onChange={(e) => setDescDraft(e.target.value)}
                    onKeyDown={handleComposerDescKeyDown}
                    rows={2}
                    aria-label="Task description"
                  />
                </div>
              )}
            </div>
          )}

          {/* Persistent Label Filter Tray - Always Visible on Today, Past Days, and Future Days */}
          {((quickLabels && quickLabels.length > 0) || isWorkspace || filterLabelId) && (
            <div className="quick-label-tray" aria-label="Task labels filter">
              <Tag size={13} className="quick-label-tray-icon" aria-hidden="true" />
              
              {/* All Tasks Pill */}
              <button
                type="button"
                className={`quick-label-pill${!filterLabelId ? " is-filtered is-selected" : ""}`}
                onClick={() => {
                  setFilterLabelId(null);
                  setLabelDraft("");
                }}
                title="Show all tasks for this day"
                aria-pressed={!filterLabelId}
              >
                All
                {labelCounts.__all__ > 0 && (
                  <span className="quick-label-count">({labelCounts.__all__})</span>
                )}
              </button>

              {/* Unlabeled (None) Pill */}
              <button
                type="button"
                className={`quick-label-pill${filterLabelId === "__none__" ? " is-filtered is-selected" : !labelDraft && !filterLabelId ? "" : ""}`}
                draggable={canAdd}
                onDragStart={(e) => canAdd && onLabelDragStart(e, "__none__")}
                onDragEnd={onLabelDragEnd}
                onClick={() => handleLabelClick("__none__")}
                title="Click to filter unlabeled tasks · Drag onto task to clear label"
                aria-pressed={filterLabelId === "__none__"}
              >
                {filterLabelId === "__none__" && (
                  <Filter size={10} className="quick-label-filter-icon" aria-hidden="true" />
                )}
                None
                {labelCounts.__none__ > 0 && (
                  <span className="quick-label-count">({labelCounts.__none__})</span>
                )}
              </button>

              {/* User Defined Labels */}
              {(quickLabels || []).map((label) => {
                const isFiltered = filterLabelId === label.id;
                const selected = isFiltered || labelDraft === label.id;
                const count = labelCounts[label.id] || 0;
                return (
                  <button
                    key={label.id}
                    type="button"
                    className={`quick-label-pill${selected ? " is-selected" : ""}${isFiltered ? " is-filtered" : ""}${draggingLabel ? " is-dragging-source" : ""}`}
                    style={{
                      "--label-bg": label.color,
                      "--label-ink": labelColorInk(label.color),
                    }}
                    draggable={canAdd}
                    onDragStart={(e) => canAdd && onLabelDragStart(e, label.id)}
                    onDragEnd={onLabelDragEnd}
                    onClick={() => handleLabelClick(label.id)}
                    onContextMenu={(e) => {
                      e.preventDefault();
                      setDeleteRequest({
                        type: "label",
                        id: label.id,
                        title: label.name,
                      });
                    }}
                    title="Click to filter by this label · Drag onto a task · Right-click to delete"
                    aria-pressed={isFiltered}
                  >
                    {isFiltered && (
                      <Filter size={10} className="quick-label-filter-icon" aria-hidden="true" />
                    )}
                    <span>{label.name}</span>
                    {count > 0 && (
                      <span className="quick-label-count">({count})</span>
                    )}
                  </button>
                );
              })}

              <button
                type="button"
                className="quick-label-create"
                onClick={() => setLabelModalOpen(true)}
                title="Create a new label"
              >
                <Plus size={13} /> Create label
              </button>
            </div>
          )}

          {filterLabelId && (
            <div className="quick-filter-banner" role="status">
              <div className="quick-filter-banner-text">
                <Filter size={13} aria-hidden="true" />
                <span>
                  Filtered by label:{" "}
                  <strong>{activeFilterObj?.name || "Label"}</strong>
                </span>
                <span className="quick-filter-banner-count">
                  ({displayList.length} {displayList.length === 1 ? "task" : "tasks"})
                </span>
              </div>
              <div className="quick-filter-banner-actions">
                {completedWithThisLabel > 0 && onOpenLogs && (
                  <button
                    type="button"
                    className="quick-filter-banner-logs"
                    onClick={() => onOpenLogs(filterLabelId)}
                    title="View completed tasks with this label in Logs"
                  >
                    <History size={12} aria-hidden="true" />
                    <span>Logs ({completedWithThisLabel})</span>
                  </button>
                )}
                <button
                  type="button"
                  className="quick-filter-banner-clear"
                  onClick={() => setFilterLabelId(null)}
                  title="Clear filter and show all tasks"
                >
                  Show all <X size={12} aria-hidden="true" />
                </button>
              </div>
            </div>
          )}

          {displayList.length === 0 && !dayHasEnded ? (
            filterLabelId ? (
              <div className="quick-tasks-empty-wrap">
                <p className="quick-tasks-empty">
                  No tasks found with label “{activeFilterObj?.name || "selected"}”.
                </p>
                <div className="quick-filter-empty-actions">
                  <button
                    type="button"
                    className="quick-filter-empty-reset"
                    onClick={() => setFilterLabelId(null)}
                  >
                    Show all tasks
                  </button>
                  {completedWithThisLabel > 0 && onOpenLogs && (
                    <button
                      type="button"
                      className="quick-filter-empty-logs-btn"
                      onClick={() => onOpenLogs(filterLabelId)}
                    >
                      <History size={13} aria-hidden="true" />
                      <span>View {completedWithThisLabel} completed {activeFilterObj?.name} {completedWithThisLabel === 1 ? "task" : "tasks"} in Logs →</span>
                    </button>
                  )}
                </div>
              </div>
            ) : (
              <p className="quick-tasks-empty">Nothing here yet—type above and press Enter.</p>
            )
          ) : displayList.length === 0 && dayHasEnded ? (
            filterLabelId ? (
              <div className="quick-tasks-empty-wrap">
                <p className="quick-tasks-empty">
                  No tasks found with label “{activeFilterObj?.name || "selected"}”.
                </p>
                <div className="quick-filter-empty-actions">
                  <button
                    type="button"
                    className="quick-filter-empty-reset"
                    onClick={() => setFilterLabelId(null)}
                  >
                    Show all tasks
                  </button>
                  {completedWithThisLabel > 0 && onOpenLogs && (
                    <button
                      type="button"
                      className="quick-filter-empty-logs-btn"
                      onClick={() => onOpenLogs(filterLabelId)}
                    >
                      <History size={13} aria-hidden="true" />
                      <span>View {completedWithThisLabel} completed {activeFilterObj?.name} {completedWithThisLabel === 1 ? "task" : "tasks"} in Logs →</span>
                    </button>
                  )}
                </div>
              </div>
            ) : (
              <p className="quick-tasks-empty">
                {missedList.length > 0
                  ? "Nothing was finished this day—open items are in Not completed below."
                  : "Nothing logged for this day."}
              </p>
            )
          ) : (
            <div className="quick-tasks-groups-wrap">
              {/* Regular Quick Tasks & Workspace Mirrors (Sorted Date-wise) */}
              {allDisplayTasks.length > 0 && (
                <ul className="quick-tasks-list">
                  {allDisplayTasks.map((item) => {
                    const workspaceRef = item.flowRef ? null : workspaceRefFor(item);
                    const labelIds = Array.isArray(item.labelIds)
                      ? item.labelIds
                      : item.labelId
                        ? [item.labelId]
                        : [];
                    const labels = labelIds.map((id) => labelsById[id]).filter(Boolean);
                    const isMirror = Boolean(workspaceRef);
                    const taskWs = workspacesById[taskWorkspaceId(item)];
                    const taskWsColor = workspaceRef?.color || taskWs?.color || null;
                    const taskWsInk = workspaceRef
                      ? workspaceColorInk(workspaceRef.color)
                      : taskWs
                        ? workspaceColorInk(taskWs.color)
                        : null;
                    return (
                      <QuickTaskRow
                        key={item.id}
                        item={item}
                        labels={labels}
                        workspaceRef={workspaceRef}
                        flowRef={null}
                        wsColor={taskWsColor}
                        wsInk={taskWsInk}
                        selectMode={selectMode}
                        isSelected={selectedTaskIds.has(item.id)}
                        onToggleSelect={toggleTaskSelection}
                        isDropTarget={!isMirror && dropTargetId === item.id}
                        onToggle={handleToggle}
                        onRequestDelete={setDeleteRequest}
                        onSnooze={handleSnooze}
                        onAddSubtask={handleAddSubtask}
                        onToggleSubtask={handleToggleSubtask}
                        onDeleteSubtask={handleDeleteSubtask}
                        {...(isMirror || selectMode ? {} : rowDragProps)}
                      />
                    );
                  })}
                </ul>
              )}

              {/* Grouped & Collapsible Everyday Flows */}
              {flowGroups.map((group) => {
                const fid = group.flowRef?.id || "flow";
                const isCollapsed = Boolean(collapsedFlows[fid]);
                const doneCount = group.items.filter((t) => t.done).length;
                const totalCount = group.items.length;
                const allDone = doneCount === totalCount;

                return (
                  <div
                    key={fid}
                    className={`quick-flow-group${isCollapsed ? " is-collapsed" : ""}`}
                    style={{ "--flow-tint": group.flowRef.color }}
                  >
                    <div
                      className="quick-flow-group-head"
                      onClick={() => toggleFlowCollapse(fid)}
                      role="button"
                      tabIndex={0}
                      aria-expanded={!isCollapsed}
                    >
                      <div className="quick-flow-group-head-left">
                        <span className="quick-flow-group-toggle" aria-hidden="true">
                          {isCollapsed ? <ChevronRight size={15} /> : <ChevronDown size={15} />}
                        </span>
                        <span className="quick-flow-group-icon">
                          <GitBranch size={13} />
                        </span>
                        <strong className="quick-flow-group-title">{group.flowRef.name}</strong>
                        <span className={`quick-flow-group-pill${allDone ? " is-done" : ""}`}>
                          {doneCount}/{totalCount} done
                        </span>
                      </div>

                      <div className="quick-flow-group-head-right" onClick={(e) => e.stopPropagation()}>
                        <Link to={`/app/flows/${fid}`} className="quick-flow-group-link">
                          Open flow <ArrowUpRight size={12} />
                        </Link>
                      </div>
                    </div>

                    {!isCollapsed && (
                      <ul className="quick-tasks-list quick-flow-group-list">
                        {group.items.map((item) => (
                          <QuickTaskRow
                            key={item.id}
                            item={item}
                            labels={[]}
                            workspaceRef={null}
                            flowRef={item.flowRef}
                            wsColor={item.flowRef?.color || null}
                            wsInk={item.flowRef?.color || null}
                            hideMirrorChip={true}
                            isDropTarget={false}
                            onToggle={handleToggle}
                            onRequestDelete={setDeleteRequest}
                            onSnooze={handleSnooze}
                          />
                        ))}
                      </ul>
                    )}
                  </div>
                );
              })}
            </div>
          )}

          {displayList.length > 0 && (
            <div className="quick-tasks-footer">
              <span>
                {filteredDayOpen.length} open
                {filteredDayDone.length > 0 ? ` · ${filteredDayDone.length} done` : ""}
                {filteredMirrorOpen.length > 0 || filteredMirrorDone.length > 0
                  ? ` · ${filteredMirrorOpen.length + filteredMirrorDone.length} from workspaces`
                  : ""}
                {filteredFlowMirrors.length > 0 ? ` · ${filteredFlowMirrors.length} from Everyday` : ""}
                {filterLabelId && (
                  <span className="quick-tasks-filter-note"> · Filter active</span>
                )}
              </span>
              <div className="quick-tasks-footer-actions">
                {filterLabelId && (
                  <button
                    type="button"
                    className="quick-tasks-clear quick-tasks-filter-clear-btn"
                    onClick={() => setFilterLabelId(null)}
                    title="Clear label filter"
                  >
                    <X size={12} /> Clear filter
                  </button>
                )}
                {filteredDayDone.length > 0 && filteredDayOpen.length === 0 && (
                  <button
                    type="button"
                    className="quick-tasks-clear"
                    onClick={() => setDeleteRequest({ type: "clear" })}
                  >
                    <X size={13} /> Clear completed
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
      </section>

      {(missedList.length > 0 || viewingToday) && (
        <section className="quick-missed" aria-label="Not completed">
          <div className="quick-section-head">
            <h2>
              <CircleAlert size={18} />
              Not completed
            </h2>
            <p>
              {viewingToday
                ? "No due date: open items move here at 12:00 AM with a delayed label. With a due date: they stay in Today until that date passes."
                : "Left unfinished when this day ended (or after the due date)."}
            </p>
          </div>

          <div className="quick-tasks-panel quick-missed-panel">
            {missedList.length === 0 ? (
              <p className="quick-tasks-empty">All clear—nothing carried past midnight.</p>
            ) : (
              <ul className="quick-tasks-list">
                {missedList.map((item) => {
                  const workspaceRef = workspaceRefFor(item);
                  const missedWs = workspacesById[taskWorkspaceId(item)];
                  const missedWsColor = workspaceRef?.color || missedWs?.color || null;
                  const missedWsInk = workspaceRef
                    ? workspaceColorInk(workspaceRef.color)
                    : missedWs
                      ? workspaceColorInk(missedWs.color)
                      : null;
                  return (
                    <QuickTaskRow
                      key={item.id}
                      item={item}
                      labels={
                        (Array.isArray(item.labelIds)
                          ? item.labelIds
                          : item.labelId
                            ? [item.labelId]
                            : []
                        )
                          .map((id) => labelsById[id])
                          .filter(Boolean)
                      }
                      workspaceRef={workspaceRef}
                      wsColor={missedWsColor}
                      wsInk={missedWsInk}
                      missed
                      selectMode={selectMode}
                      isSelected={selectedTaskIds.has(item.id)}
                      onToggleSelect={toggleTaskSelection}
                      isDropTarget={!workspaceRef && dropTargetId === item.id}
                      onToggle={handleToggle}
                      onRequestDelete={setDeleteRequest}
                      onSnooze={handleSnooze}
                      onAddSubtask={handleAddSubtask}
                      onToggleSubtask={handleToggleSubtask}
                      onDeleteSubtask={handleDeleteSubtask}
                      {...(workspaceRef || selectMode ? {} : rowDragProps)}
                    />
                  );
                })}
              </ul>
            )}
          </div>
        </section>
      )}

      <CreateLabelModal
        open={labelModalOpen}
        onClose={() => setLabelModalOpen(false)}
        onCreate={handleCreateLabel}
      />

      <MoodTrackerModal
        open={moodModalOpen}
        onClose={() => setMoodModalOpen(false)}
      />

      <OnePasswordGate
        open={Boolean(deleteRequest)}
        title={
          deleteRequest?.type === "clear"
            ? "Clear all completed tasks"
            : deleteRequest?.type === "batch"
              ? `Delete ${deleteRequest?.count || 0} selected tasks`
              : deleteRequest?.type === "label"
                ? `Delete label “${deleteRequest?.title || ""}”`
                : deleteRequest?.type === "clear-label"
                  ? `Remove label “${deleteRequest?.title || ""}”`
                  : `Delete “${deleteRequest?.title || "task"}”`
        }
        description={
          deleteRequest?.type === "batch"
            ? `Answer your One Password question to permanently delete ${deleteRequest?.count || 0} selected tasks.`
            : deleteRequest?.type === "label"
              ? "Tasks keep their text; this label is removed from them."
              : deleteRequest?.type === "clear-label"
                ? "Answer your One Password question to remove this label from the task."
                : "Answer your One Password question to delete this."
        }
        onClose={() => setDeleteRequest(null)}
        onConfirm={() => {
          const pending = deleteRequest;
          setDeleteRequest(null);
          runDelete(pending);
        }}
      />

      {selectMode && (
        <aside className="quick-batch-bar" role="toolbar" aria-label="Batch actions">
          <div className="quick-batch-info">
            <button
              type="button"
              className="quick-batch-btn quick-batch-select-all"
              onClick={handleSelectAll}
            >
              <CheckSquare size={13} />
              <span>
                {selectedTaskIds.size === deletableTaskIds.length && deletableTaskIds.length > 0
                  ? "Deselect all"
                  : `Select all (${deletableTaskIds.length})`}
              </span>
            </button>
            <span className="quick-batch-count">
              <strong>{selectedTaskIds.size}</strong> selected
            </span>
          </div>

          <div className="quick-batch-actions">
            <button
              type="button"
              className="quick-batch-btn quick-batch-delete"
              disabled={selectedTaskIds.size === 0}
              onClick={requestBatchDelete}
            >
              <Trash2 size={13} />
              <span>Delete {selectedTaskIds.size > 0 ? `(${selectedTaskIds.size})` : ""}</span>
            </button>
            <button
              type="button"
              className="quick-batch-btn quick-batch-cancel"
              onClick={() => {
                setSelectMode(false);
                setSelectedTaskIds(new Set());
              }}
            >
              <X size={13} />
              <span>Cancel</span>
            </button>
          </div>
        </aside>
      )}
    </div>
  );
}
