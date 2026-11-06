import React, { useState, useRef, useEffect, useMemo } from "react";
import { Repeat, Calendar, Check, ChevronDown } from "lucide-react";
import {
  WEEKDAY_OPTIONS,
  normalizeDaysOfWeek,
  formatDaysOfWeekLabel,
  getStepCadenceLabel,
} from "../lib/flowService";

const INTERVAL_OPTIONS = [
  { value: 0, label: "Daily (Every day)", desc: "Repeats every single day" },
  { value: 1, label: "Alternate (1 day gap)", desc: "Every other day" },
  { value: 2, label: "Every 3 days (2 days gap)", desc: "2 days off in between" },
  { value: 3, label: "Every 4 days (3 days gap)", desc: "3 days off in between" },
  { value: 4, label: "Every 5 days (4 days gap)", desc: "4 days off in between" },
  { value: 6, label: "Weekly (6 days gap)", desc: "Once a week" },
];

const PRESETS = [
  { id: "weekdays", label: "Weekdays (Mon–Fri)", days: [1, 2, 3, 4, 5] },
  { id: "weekends", label: "Weekends (Sat–Sun)", days: [6, 0] },
  { id: "all", label: "All days", days: [1, 2, 3, 4, 5, 6, 0] },
];

export default function RepeatCadencePicker({
  gapDays = null,
  daysOfWeek = null,
  onChange,
  allowKeepCurrent = false,
  isKeepCurrent = false,
  size = "md",
  disabled = false,
  align = "left",
}) {
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef(null);

  const cleanDays = useMemo(() => normalizeDaysOfWeek(daysOfWeek), [daysOfWeek]);
  const hasSpecificDays = Boolean(cleanDays && cleanDays.length > 0);

  // Initial tab based on whether specific weekdays are configured
  const [mode, setMode] = useState(() => (hasSpecificDays ? "weekdays" : "interval"));

  // Synchronize mode if props change externally
  useEffect(() => {
    if (hasSpecificDays) {
      setMode("weekdays");
    } else if (!isKeepCurrent && gapDays !== null) {
      setMode("interval");
    }
  }, [hasSpecificDays, isKeepCurrent, gapDays]);

  // Click outside and ESC handlers
  useEffect(() => {
    if (!isOpen) return;

    function handleClickOutside(e) {
      if (containerRef.current && !containerRef.current.contains(e.target)) {
        setIsOpen(false);
      }
    }

    function handleKeyDown(e) {
      if (e.key === "Escape") {
        setIsOpen(false);
      }
    }

    document.addEventListener("mousedown", handleClickOutside);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [isOpen]);

  // Trigger label text
  const displayLabel = useMemo(() => {
    if (allowKeepCurrent && isKeepCurrent) return "Keep current";
    if (hasSpecificDays) return formatDaysOfWeekLabel(cleanDays);
    return getStepCadenceLabel(gapDays ?? 0);
  }, [allowKeepCurrent, isKeepCurrent, hasSpecificDays, cleanDays, gapDays]);

  const handleSelectInterval = (val) => {
    onChange?.({
      gapDays: val,
      daysOfWeek: null,
      isKeepCurrent: false,
    });
    setIsOpen(false);
  };

  const handleSelectKeepCurrent = () => {
    onChange?.({
      gapDays: null,
      daysOfWeek: null,
      isKeepCurrent: true,
    });
    setIsOpen(false);
  };

  const handleToggleDay = (dayId) => {
    const current = new Set(cleanDays || []);
    if (current.has(dayId)) {
      current.delete(dayId);
    } else {
      current.add(dayId);
    }
    const nextArr = normalizeDaysOfWeek(Array.from(current));
    onChange?.({
      gapDays: null,
      daysOfWeek: nextArr,
      isKeepCurrent: false,
    });
  };

  const handleApplyPreset = (presetDays) => {
    onChange?.({
      gapDays: null,
      daysOfWeek: normalizeDaysOfWeek(presetDays),
      isKeepCurrent: false,
    });
  };

  const handleClearWeekdays = () => {
    onChange?.({
      gapDays: 0,
      daysOfWeek: null,
      isKeepCurrent: false,
    });
  };

  return (
    <div
      ref={containerRef}
      className={`repeat-cadence-picker${size === "sm" ? " is-sm" : ""}${disabled ? " is-disabled" : ""}`}
    >
      <button
        type="button"
        disabled={disabled}
        className={`repeat-cadence-trigger${isOpen ? " is-open" : ""}${size === "sm" ? " size-sm" : ""}`}
        onClick={() => setIsOpen((prev) => !prev)}
        aria-haspopup="dialog"
        aria-expanded={isOpen}
      >
        <span className="repeat-trigger-left">
          {hasSpecificDays ? (
            <Calendar size={size === "sm" ? 12 : 13} className="repeat-trigger-icon" />
          ) : (
            <Repeat size={size === "sm" ? 12 : 13} className="repeat-trigger-icon" />
          )}
          <span className="repeat-trigger-text" title={displayLabel}>
            {displayLabel}
          </span>
        </span>
        <ChevronDown
          size={size === "sm" ? 12 : 14}
          className={`repeat-trigger-chevron${isOpen ? " is-rotated" : ""}`}
        />
      </button>

      {isOpen && (
        <div
          className={`repeat-cadence-popover ${align === "right" ? "align-right" : "align-left"}`}
          role="dialog"
          aria-label="Repeat cadence selector"
        >
          {/* Dual Mode Switcher Tabs */}
          <div className="repeat-cadence-tabs" role="tablist">
            <button
              type="button"
              role="tab"
              aria-selected={mode === "interval"}
              className={`repeat-cadence-tab${mode === "interval" ? " is-active" : ""}`}
              onClick={() => setMode("interval")}
            >
              <Repeat size={12} />
              <span>Interval / Gap</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === "weekdays"}
              className={`repeat-cadence-tab${mode === "weekdays" ? " is-active" : ""}`}
              onClick={() => setMode("weekdays")}
            >
              <Calendar size={12} />
              <span>Specific Days</span>
            </button>
          </div>

          {/* Tab 1: Interval / Gap Mode */}
          {mode === "interval" && (
            <div className="repeat-interval-content">
              {allowKeepCurrent && (
                <button
                  type="button"
                  className={`repeat-cadence-item${isKeepCurrent ? " is-selected" : ""}`}
                  onClick={handleSelectKeepCurrent}
                >
                  <div className="repeat-item-body">
                    <span className="repeat-item-label">Keep current</span>
                    <span className="repeat-item-desc">Leave existing cadence unchanged</span>
                  </div>
                  {isKeepCurrent && <Check size={14} className="repeat-item-check" />}
                </button>
              )}

              {INTERVAL_OPTIONS.map((opt) => {
                const isSelected = !isKeepCurrent && !hasSpecificDays && (gapDays ?? 0) === opt.value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    className={`repeat-cadence-item${isSelected ? " is-selected" : ""}`}
                    onClick={() => handleSelectInterval(opt.value)}
                  >
                    <div className="repeat-item-body">
                      <span className="repeat-item-label">{opt.label}</span>
                      <span className="repeat-item-desc">{opt.desc}</span>
                    </div>
                    {isSelected && <Check size={14} className="repeat-item-check" />}
                  </button>
                );
              })}
            </div>
          )}

          {/* Tab 2: Specific Weekdays Multi-Select Mode */}
          {mode === "weekdays" && (
            <div className="repeat-weekdays-content">
              {/* Quick Preset Buttons */}
              <div className="repeat-cadence-presets">
                {PRESETS.map((p) => {
                  const active =
                    cleanDays &&
                    cleanDays.length === p.days.length &&
                    p.days.every((d) => cleanDays.includes(d));
                  return (
                    <button
                      key={p.id}
                      type="button"
                      className={`repeat-preset-btn${active ? " is-active" : ""}`}
                      onClick={() => handleApplyPreset(p.days)}
                    >
                      {p.label}
                    </button>
                  );
                })}
                <button
                  type="button"
                  className="repeat-preset-btn is-clear"
                  onClick={handleClearWeekdays}
                  title="Reset to Daily"
                >
                  Daily
                </button>
              </div>

              {/* 7 Days of the Week Pills (Multi-Select) */}
              <div className="repeat-weekdays-grid">
                {WEEKDAY_OPTIONS.map((day) => {
                  const isSelected = Boolean(cleanDays && cleanDays.includes(day.id));
                  return (
                    <button
                      key={day.id}
                      type="button"
                      className={`repeat-weekday-btn${isSelected ? " is-selected" : ""}`}
                      onClick={() => handleToggleDay(day.id)}
                      title={`${day.full} (${isSelected ? "Active - click to remove" : "Click to select"})`}
                      aria-pressed={isSelected}
                    >
                      <span className="repeat-weekday-short">{day.short}</span>
                      {isSelected && <span className="repeat-weekday-dot" />}
                    </button>
                  );
                })}
              </div>

              {/* Live Preview Summary */}
              <div className="repeat-cadence-summary">
                {cleanDays && cleanDays.length > 0 ? (
                  <>
                    <span className="repeat-summary-highlight">
                      {formatDaysOfWeekLabel(cleanDays)}
                    </span>
                    <span className="repeat-summary-sub">
                      ({cleanDays.length} {cleanDays.length === 1 ? "day" : "days"} per week)
                    </span>
                  </>
                ) : (
                  <span className="repeat-summary-empty">
                    Select 1 or more days above, or click "Daily"
                  </span>
                )}
              </div>

              {/* Done button to close */}
              <div className="repeat-popover-footer">
                <button
                  type="button"
                  className="repeat-done-btn"
                  onClick={() => setIsOpen(false)}
                >
                  Done
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
