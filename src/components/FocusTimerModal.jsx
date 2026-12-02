import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import {
  CheckCircle2,
  Coffee,
  Flame,
  Headphones,
  Minimize2,
  Minus,
  Pause,
  Play,
  Plus,
  RotateCcw,
  SkipForward,
  Sparkles,
  Timer,
  VolumeX,
  X,
  Zap,
} from "lucide-react";
import { useTaskStore } from "../store/useTaskStore";
import {
  playChimeSound,
  playDialTickSound,
  startAmbientFocusNoise,
  stopAmbientFocusNoise,
  triggerConfetti,
} from "../lib/audioConfetti";
import { todayKey } from "../lib/date";

const MODES = [
  { id: "focus", label: "Focus", seconds: 25 * 60, icon: Flame, color: "#fecaca", ink: "#991b1b" },
  { id: "oneHour", label: "1 Hr Work", seconds: 60 * 60, icon: Timer, color: "#fed7aa", ink: "#9a3412" },
  { id: "shortBreak", label: "Short break", seconds: 5 * 60, icon: Coffee, color: "#bbf7d0", ink: "#166534" },
  { id: "longBreak", label: "Long break", seconds: 15 * 60, icon: Sparkles, color: "#bae6fd", ink: "#075985" },
];

const DIAL_PRESETS = [5, 10, 15, 25, 45, 60, 90];
const EXTEND_OPTIONS = [10, 20, 30, 40, 50];
const MIN_DIAL_MINS = 1;
const MAX_DIAL_MINS = 120;

const MOTIVATION_QUOTE = "Small daily improvements over time lead to stunning results.";
const MOTIVATION_AUTHOR = "Robin Sharma";

function formatClockEta(secondsAhead) {
  if (!Number.isFinite(secondsAhead) || secondsAhead <= 0) return null;
  const target = new Date(Date.now() + secondsAhead * 1000);
  return target.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
}

function MotivationToast({ onClose }) {
  return (
    <motion.div
      className="focus-motivation-overlay"
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      onClick={onClose}
    >
      <motion.div
        className="focus-motivation-card"
        initial={{ scale: 0.9, opacity: 0, y: 12 }}
        animate={{ scale: 1, opacity: 1, y: 0 }}
        exit={{ scale: 0.95, opacity: 0, y: 6 }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="focus-motivation-icon"><Zap size={22} /></div>
        <p className="focus-motivation-msg">
          Hey, one hour is enough for today.<br />
          If you keep going, other tasks will get crowded out.<br />
          Every day, just a little — <strong>but in consistency.</strong>
        </p>
        <blockquote className="focus-motivation-quote">
          "{MOTIVATION_QUOTE}"
          <cite>— {MOTIVATION_AUTHOR}</cite>
        </blockquote>
        <button type="button" className="button button-primary focus-motivation-close" onClick={onClose}>
          Got it 💪
        </button>
      </motion.div>
    </motion.div>
  );
}

export default function FocusTimerModal({ open, onClose }) {
  const focusTimer = useTaskStore((s) => s.focusTimer);
  const setFocusTimer = useTaskStore((s) => s.setFocusTimer);
  const extendFocusTimer = useTaskStore((s) => s.extendFocusTimer);
  const soundEnabled = useTaskStore((s) => s.soundEnabled);

  const [minimized, setMinimized] = useState(false);
  const [hasExtended, setHasExtended] = useState(false);
  const [showMotivation, setShowMotivation] = useState(false);
  const [ambientOn, setAmbientOn] = useState(false);
  const [isDraggingDial, setIsDraggingDial] = useState(false);

  const svgRef = useRef(null);
  const dragRef = useRef({
    active: false,
    lastDeg: 0,
    accDeg: 150,
    lastMins: 25,
  });

  const currentMode = MODES.find((m) => m.id === focusTimer.mode) || MODES[0];
  const totalSeconds =
    Number(focusTimer.durationSeconds) > 0
      ? Number(focusTimer.durationSeconds)
      : currentMode.seconds;
  const totalMinutes = Math.max(1, Math.round(totalSeconds / 60));
  const currentMinsRounded = Math.max(
    MIN_DIAL_MINS,
    Math.min(MAX_DIAL_MINS, Math.round((focusTimer.secondsLeft || totalSeconds) / 60))
  );

  // Ambient brown-noise lifecycle tied to running state & toggle
  useEffect(() => {
    if (ambientOn && focusTimer.running && focusTimer.secondsLeft > 0) {
      startAmbientFocusNoise();
    } else {
      stopAmbientFocusNoise();
    }
  }, [ambientOn, focusTimer.running, focusTimer.secondsLeft]);

  useEffect(() => () => stopAmbientFocusNoise(), []);

  // Screen WakeLock to prevent screen timeout while timer is running
  useEffect(() => {
    let wakeLock = null;
    if (focusTimer.running && "wakeLock" in navigator) {
      navigator.wakeLock.request("screen").then((lock) => {
        wakeLock = lock;
      }).catch(() => {});
    }
    return () => {
      if (wakeLock) wakeLock.release().catch(() => {});
    };
  }, [focusTimer.running]);

  // Timestamp-based synchronization that survives tab backgrounding, app switching, and sleep
  useEffect(() => {
    function syncTime() {
      const timer = useTaskStore.getState().focusTimer;
      if (!timer.running) return;

      const baseDuration =
        Number(timer.durationSeconds) > 0
          ? Number(timer.durationSeconds)
          : (MODES.find((m) => m.id === timer.mode)?.seconds || 1500);

      const targetEnd = timer.targetEndTime || (Date.now() + (timer.secondsLeft ?? baseDuration) * 1000);
      const remaining = Math.max(0, Math.ceil((targetEnd - Date.now()) / 1000));

      if (remaining <= 0) {
        const state = useTaskStore.getState();
        const curTimer = state.focusTimer || {};
        if (curTimer.autoCompleted && curTimer.sessionId && (curTimer.secondsLeft ?? 0) <= 0) {
          setFocusTimer({ running: false, secondsLeft: 0, targetEndTime: null });
          return;
        }
        if (soundEnabled) playChimeSound();
        triggerConfetti();

        const { taskId, flowId, mode, taskTitle, sessionId, extendedMinutes } = curTimer;

        if (taskId) {
          if (flowId) {
            state.completeFlowStepDirect(flowId, taskId);
          } else {
            const qTask = (state.quickTasks || []).find((t) => t.id === taskId);
            if (qTask && !qTask.done) {
              state.toggleQuickTask(taskId);
            }
          }
        }

        const curSessionId =
          sessionId ||
          (typeof crypto !== "undefined" && crypto.randomUUID
            ? crypto.randomUUID()
            : String(Date.now()));
        const durMin = Math.max(1, Math.round(baseDuration / 60));
        state.recordFocusSession({
          id: curSessionId,
          taskId: taskId || null,
          taskTitle: taskTitle || (mode === "oneHour" ? "1 Hr Deep Work" : "Focus Session"),
          flowId: flowId || null,
          mode: mode || "focus",
          durationMinutes: durMin,
          extendedMinutes: extendedMinutes || 0,
          completedAt: new Date().toISOString(),
          dateKey: todayKey(),
        });

        setFocusTimer({
          secondsLeft: 0,
          running: false,
          targetEndTime: null,
          sessionId: curSessionId,
          autoCompleted: true,
        });
      } else if (remaining !== timer.secondsLeft) {
        setFocusTimer((prev) => ({
          ...prev,
          secondsLeft: remaining,
        }));
      }
    }

    syncTime();
    window.addEventListener("focus", syncTime);
    document.addEventListener("visibilitychange", syncTime);

    let interval = null;
    if (focusTimer.running) {
      interval = setInterval(syncTime, 500);
    }

    return () => {
      window.removeEventListener("focus", syncTime);
      document.removeEventListener("visibilitychange", syncTime);
      if (interval) clearInterval(interval);
    };
  }, [focusTimer.running, focusTimer.targetEndTime, setFocusTimer, soundEnabled]);

  const applyDialMinutes = useCallback(
    (nextMins, playClick = false) => {
      const clamped = Math.max(MIN_DIAL_MINS, Math.min(MAX_DIAL_MINS, Math.round(nextMins)));
      const nextSecs = clamped * 60;
      const cur = useTaskStore.getState().focusTimer || {};
      const isExtensionEligible = Boolean(
        cur.autoCompleted ||
        (cur.sessionId && cur.secondsLeft <= 0) ||
        (!hasExtended && cur.extendedMinutes > 0 && cur.sessionId)
      );

      if (isExtensionEligible) {
        if (hasExtended) {
          setShowMotivation(true);
          return;
        }
        setShowMotivation(false);
        setFocusTimer((prev) => ({
          ...prev,
          active: true,
          extendedMinutes: clamped,
          secondsLeft: nextSecs,
          running: false,
          targetEndTime: null,
          autoCompleted: false,
        }));
      } else {
        setHasExtended(false);
        setShowMotivation(false);
        setFocusTimer((prev) => ({
          ...prev,
          durationSeconds: nextSecs,
          secondsLeft: nextSecs,
          extendedMinutes: 0,
          running: false,
          targetEndTime: null,
          autoCompleted: false,
        }));
      }
      if (playClick && soundEnabled) {
        playDialTickSound();
      }
    },
    [hasExtended, setFocusTimer, soundEnabled]
  );

  function switchMode(modeId) {
    const target = MODES.find((m) => m.id === modeId) || MODES[0];
    setHasExtended(false);
    setShowMotivation(false);
    setFocusTimer({
      mode: modeId,
      durationSeconds: target.seconds,
      secondsLeft: target.seconds,
      extendedMinutes: 0,
      sessionId: null,
      running: false,
      targetEndTime: null,
      autoCompleted: false,
    });
  }

  function togglePlay() {
    if (focusTimer.secondsLeft <= 0) {
      setHasExtended(false);
      setShowMotivation(false);
      setFocusTimer({
        secondsLeft: totalSeconds,
        durationSeconds: totalSeconds,
        extendedMinutes: 0,
        sessionId: null,
        running: true,
        autoCompleted: false,
      });
      return;
    }
    if (!focusTimer.running && !hasExtended && focusTimer.extendedMinutes > 0 && focusTimer.sessionId) {
      const state = useTaskStore.getState();
      const existing = (state.focusHistory || []).find((x) => x.id === focusTimer.sessionId);
      const durMin = existing?.durationMinutes || Math.max(1, Math.round((focusTimer.durationSeconds || 3600) / 60));
      setHasExtended(true);
      setShowMotivation(false);
      state.recordFocusSession({
        id: focusTimer.sessionId,
        taskId: focusTimer.taskId || null,
        taskTitle: focusTimer.taskTitle || "1 Hr Deep Work",
        flowId: focusTimer.flowId || null,
        mode: focusTimer.mode || "oneHour",
        durationMinutes: durMin,
        extendedMinutes: focusTimer.extendedMinutes,
        completedAt: existing?.completedAt || new Date().toISOString(),
        dateKey: existing?.dateKey || todayKey(),
      });
      setFocusTimer((prev) => ({ ...prev, running: true, autoCompleted: true }));
      return;
    }
    if (!focusTimer.running && focusTimer.secondsLeft === totalSeconds) {
      setHasExtended(false);
      setShowMotivation(false);
    }
    setFocusTimer((prev) => ({ ...prev, running: !prev.running }));
  }

  function reset() {
    setHasExtended(false);
    setShowMotivation(false);
    setFocusTimer({
      secondsLeft: totalSeconds,
      durationSeconds: totalSeconds,
      running: false,
      targetEndTime: null,
      autoCompleted: false,
    });
  }

  function skip() {
    const nextMode = focusTimer.mode === "focus" ? "shortBreak" : "focus";
    switchMode(nextMode);
  }

  function handleExtend(mins) {
    if (hasExtended) {
      setShowMotivation(true);
      return;
    }
    setHasExtended(true);
    extendFocusTimer(mins);
  }

  // Dial SVG geometry
  const size = 236;
  const cx = size / 2;
  const cy = size / 2;
  const stroke = 12;
  const r = 94;
  const c = 2 * Math.PI * r;

  const isAdjustMode = !focusTimer.running;
  const activeDisplayMins =
    focusTimer.secondsLeft <= 0
      ? totalMinutes
      : Math.max(1, Math.min(MAX_DIAL_MINS, Math.round(focusTimer.secondsLeft / 60)));

  // Calculate visual arc progress & handle position
  const isLapTwo = isAdjustMode && activeDisplayMins > 60;
  const arcFraction = focusTimer.running
    ? Math.max(0, Math.min(1, totalSeconds > 0 ? focusTimer.secondsLeft / totalSeconds : 0))
    : focusTimer.secondsLeft <= 0
    ? 1
    : (activeDisplayMins > 60 ? activeDisplayMins - 60 : activeDisplayMins) / 60;
  const dialAngleDeg = arcFraction * 360;

  const offset = c - arcFraction * c;
  const handleRad = ((dialAngleDeg - 90) * Math.PI) / 180;
  const handleX = cx + r * Math.cos(handleRad);
  const handleY = cy + r * Math.sin(handleRad);

  const getPointerDegrees = (clientX, clientY) => {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect) return 0;
    const centerX = rect.left + rect.width / 2;
    const centerY = rect.top + rect.height / 2;
    const dx = clientX - centerX;
    const dy = clientY - centerY;
    const deg = ((Math.atan2(dy, dx) * 180) / Math.PI + 90 + 360) % 360;
    return deg;
  };

  function handleDialPointerDown(e) {
    if (focusTimer.running) return;
    if (e.button !== undefined && e.button !== 0) return;

    const svgEl = svgRef.current;
    if (!svgEl) return;
    svgEl.setPointerCapture?.(e.pointerId);

    const rect = svgEl.getBoundingClientRect();
    const scaleX = size / rect.width;
    const scaleY = size / rect.height;
    const localX = (e.clientX - rect.left) * scaleX;
    const localY = (e.clientY - rect.top) * scaleY;
    const distFromCenter = Math.hypot(localX - cx, localY - cy);

    // Ignore clicks in the middle digital display area so users can click buttons cleanly
    if (distFromCenter < 56) return;

    const deg = getPointerDegrees(e.clientX, e.clientY);
    const distToHandle = Math.hypot(localX - handleX, localY - handleY);

    let startMins;
    let startAccDeg;
    if (distToHandle <= 26) {
      startMins = activeDisplayMins;
      startAccDeg = startMins * 6;
    } else {
      startMins = deg < 5 ? 60 : Math.max(1, Math.min(60, Math.round(deg / 6)));
      startAccDeg = startMins * 6;
    }

    dragRef.current = {
      active: true,
      lastDeg: deg,
      accDeg: startAccDeg,
      lastMins: startMins,
    };
    setIsDraggingDial(true);

    if (distToHandle > 26 && startMins !== activeDisplayMins) {
      applyDialMinutes(startMins, true);
    }
  }

  function handleDialPointerMove(e) {
    if (!dragRef.current.active || focusTimer.running) return;
    const deg = getPointerDegrees(e.clientX, e.clientY);
    let delta = deg - dragRef.current.lastDeg;
    if (delta > 180) delta -= 360;
    if (delta < -180) delta += 360;

    const nextAccDeg = Math.max(
      MIN_DIAL_MINS * 6,
      Math.min(MAX_DIAL_MINS * 6, dragRef.current.accDeg + delta)
    );
    dragRef.current.lastDeg = deg;
    dragRef.current.accDeg = nextAccDeg;

    const nextMins = Math.max(MIN_DIAL_MINS, Math.min(MAX_DIAL_MINS, Math.round(nextAccDeg / 6)));
    if (nextMins !== dragRef.current.lastMins) {
      dragRef.current.lastMins = nextMins;
      applyDialMinutes(nextMins, true);
    }
  }

  function handleDialPointerUp(e) {
    if (!dragRef.current.active) return;
    dragRef.current.active = false;
    setIsDraggingDial(false);
    svgRef.current?.releasePointerCapture?.(e.pointerId);
  }

  function handleDialKeyDown(e) {
    if (focusTimer.running) return;
    const step = e.shiftKey ? 5 : 1;
    if (e.key === "ArrowRight" || e.key === "ArrowUp") {
      e.preventDefault();
      applyDialMinutes(currentMinsRounded + step, true);
    } else if (e.key === "ArrowLeft" || e.key === "ArrowDown") {
      e.preventDefault();
      applyDialMinutes(currentMinsRounded - step, true);
    }
  }

  const tickMarks = useMemo(() => {
    const arr = [];
    for (let i = 0; i < 60; i += 1) {
      const major = i % 5 === 0;
      const angle = ((i * 6 - 90) * Math.PI) / 180;
      const rIn = major ? 74 : 78;
      const rOut = major ? 82 : 81;
      arr.push({
        i,
        major,
        x1: cx + rIn * Math.cos(angle),
        y1: cy + rIn * Math.sin(angle),
        x2: cx + rOut * Math.cos(angle),
        y2: cy + rOut * Math.sin(angle),
      });
    }
    return arr;
  }, [cx, cy]);

  const mins = Math.floor(focusTimer.secondsLeft / 60);
  const secs = focusTimer.secondsLeft % 60;
  const formattedTime = `${String(mins).padStart(2, "0")}:${String(secs).padStart(2, "0")}`;
  const etaLabel = focusTimer.secondsLeft > 0 ? formatClockEta(focusTimer.secondsLeft) : null;

  const hasActiveSession = Boolean(
    focusTimer.active || focusTimer.running || focusTimer.secondsLeft < totalSeconds
  );

  function handleAbort() {
    setAmbientOn(false);
    setFocusTimer({
      abortedTaskId: focusTimer.taskId || null,
      active: false,
      running: false,
      taskId: null,
      flowId: null,
      taskTitle: "",
      mode: "focus",
      secondsLeft: 1500,
      durationSeconds: 1500,
      targetEndTime: null,
      autoCompleted: false,
    });
    setMinimized(false);
  }

  // Mini floating pill at the bottom right when minimized or running/paused in background
  if (!open && (minimized || hasActiveSession)) {
    return (
      <motion.div
        className="focus-mini-pill"
        initial={{ y: 20, opacity: 0 }}
        animate={{ y: 0, opacity: 1 }}
        exit={{ y: 20, opacity: 0 }}
        onClick={() => {
          setMinimized(false);
          window.dispatchEvent(new CustomEvent("open-focus-timer"));
        }}
        style={{
          "--pill-bg": currentMode.color,
          "--pill-ink": currentMode.ink,
        }}
      >
        <div className={`focus-mini-pulse${!focusTimer.running ? " is-paused" : ""}`} />
        <currentMode.icon size={15} />
        <strong>{formattedTime}</strong>
        <span className="focus-mini-label">
          {focusTimer.secondsLeft <= 0
            ? "Completed"
            : focusTimer.running
            ? focusTimer.extendedMinutes > 0
              ? `+${focusTimer.extendedMinutes}m`
              : currentMode.label
            : "Paused"}
        </span>

        {focusTimer.secondsLeft <= 0 ? (
          <div className="focus-mini-done-group" onClick={(e) => e.stopPropagation()}>
            <span className="focus-mini-done-badge">✓ Ticked</span>
            <div className="focus-mini-ext-chips">
              {EXTEND_OPTIONS.map((m) => (
                <button
                  key={m}
                  type="button"
                  className="focus-mini-ext-btn"
                  onClick={() => handleExtend(m)}
                  title={hasExtended ? "Limit reached" : `Extend timer by ${m} mins`}
                >
                  +{m}m
                </button>
              ))}
            </div>
            <button
              type="button"
              className="focus-mini-close"
              onClick={(e) => {
                e.stopPropagation();
                handleAbort();
              }}
              aria-label="Close session"
              title="Close"
            >
              <X size={12} />
            </button>
          </div>
        ) : (
          <>
            <button
              type="button"
              className="focus-mini-action"
              onClick={(e) => {
                e.stopPropagation();
                togglePlay();
              }}
              aria-label={focusTimer.running ? "Pause" : "Resume"}
              title={focusTimer.running ? "Pause" : "Resume"}
            >
              {focusTimer.running ? <Pause size={13} /> : <Play size={13} />}
            </button>
            <button
              type="button"
              className="focus-mini-close"
              onClick={(e) => {
                e.stopPropagation();
                handleAbort();
              }}
              aria-label="Abort focus session"
              title="Abort focus session"
            >
              <X size={12} />
            </button>
          </>
        )}

        <AnimatePresence>
          {showMotivation && (
            <MotivationToast onClose={() => setShowMotivation(false)} />
          )}
        </AnimatePresence>
      </motion.div>
    );
  }

  if (!open) return null;

  return (
    <AnimatePresence>
      <motion.div
        className="modal-backdrop"
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0 }}
        onClick={onClose}
      >
        <motion.div
          className="focus-modal-card"
          initial={{ scale: 0.95, opacity: 0, y: 14 }}
          animate={{ scale: 1, opacity: 1, y: 0 }}
          exit={{ scale: 0.95, opacity: 0, y: 10 }}
          onClick={(e) => e.stopPropagation()}
          style={{
            "--timer-bg": currentMode.color,
            "--timer-ink": currentMode.ink,
          }}
        >
          <div className="focus-modal-header">
            <div className="focus-modal-title">
              <Timer size={18} />
              <h2>Focus Timer</h2>
            </div>
            <div className="focus-modal-head-actions">
              <button
                type="button"
                className={`icon-button focus-ambient-btn${ambientOn ? " is-active" : ""}`}
                onClick={() => setAmbientOn((v) => !v)}
                title={ambientOn ? "Turn off ambient focus sound" : "Play soothing ambient brown noise while in session"}
                aria-label="Toggle ambient focus sound"
                aria-pressed={ambientOn}
              >
                {ambientOn ? <Headphones size={16} /> : <VolumeX size={16} />}
              </button>
              <button
                type="button"
                className="icon-button"
                onClick={() => setMinimized(true)}
                title="Minimize to floating pill"
                aria-label="Minimize"
              >
                <Minimize2 size={16} />
              </button>
              <button
                type="button"
                className="icon-button"
                onClick={onClose}
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>
          </div>

          <div className="focus-mode-tabs" role="tablist">
            {MODES.map((m) => {
              const active = focusTimer.mode === m.id;
              const Icon = m.icon;
              return (
                <button
                  key={m.id}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  className={`focus-mode-chip${active ? " is-active" : ""}`}
                  onClick={() => switchMode(m.id)}
                >
                  <Icon size={14} />
                  <span>{m.label}</span>
                </button>
              );
            })}
          </div>

          {focusTimer.taskId ? (
            <div className="focus-task-banner">
              <span>Working on:</span>
              <strong>{focusTimer.taskTitle || "Linked Task"}</strong>
            </div>
          ) : (
            <div className="focus-intention-wrap">
              <input
                type="text"
                className="text-input focus-intention-input"
                placeholder="What are you focusing on? (optional)"
                value={focusTimer.taskTitle || ""}
                maxLength={80}
                onChange={(e) =>
                  setFocusTimer((prev) => ({
                    ...prev,
                    taskTitle: e.target.value,
                  }))
                }
                aria-label="Session focus intention"
              />
            </div>
          )}

          {/* Rotary Circular Dialer Stage */}
          <div
            className={`focus-ring-stage is-dialer${isAdjustMode ? " is-interactive" : " is-running"}${isDraggingDial ? " is-dragging" : ""}`}
            role="slider"
            tabIndex={isAdjustMode ? 0 : -1}
            aria-label="Focus duration dial in minutes"
            aria-valuemin={MIN_DIAL_MINS}
            aria-valuemax={MAX_DIAL_MINS}
            aria-valuenow={currentMinsRounded}
            aria-valuetext={`${currentMinsRounded} minutes`}
            onKeyDown={handleDialKeyDown}
          >
            <svg
              ref={svgRef}
              width={size}
              height={size}
              viewBox={`0 0 ${size} ${size}`}
              className="focus-dial-svg"
              onPointerDown={handleDialPointerDown}
              onPointerMove={handleDialPointerMove}
              onPointerUp={handleDialPointerUp}
              onPointerCancel={handleDialPointerUp}
            >
              {/* Base dial track (tinted fully if > 60m Lap 2) */}
              <circle
                className={`focus-ring-track${isLapTwo ? " is-lap-two" : ""}`}
                cx={cx}
                cy={cy}
                r={r}
                fill="none"
                strokeWidth={stroke}
              />

              {/* Radial 60-minute tick marks */}
              <g className="focus-dial-ticks" aria-hidden="true">
                {tickMarks.map((t) => (
                  <line
                    key={t.i}
                    x1={t.x1}
                    y1={t.y1}
                    x2={t.x2}
                    y2={t.y2}
                    className={t.major ? "is-major" : ""}
                  />
                ))}
              </g>

              {/* Cardinal minute numbers */}
              <g className="focus-dial-labels" aria-hidden="true">
                <text x={cx} y={cy - 60} textAnchor="middle" dominantBaseline="central">60</text>
                <text x={cx + 60} y={cy} textAnchor="middle" dominantBaseline="central">15</text>
                <text x={cx} y={cy + 60} textAnchor="middle" dominantBaseline="central">30</text>
                <text x={cx - 60} y={cy} textAnchor="middle" dominantBaseline="central">45</text>
              </g>

              {/* Active progress / dial duration arc */}
              <circle
                className={`focus-ring-val${isDraggingDial ? " is-instant" : ""}`}
                cx={cx}
                cy={cy}
                r={r}
                fill="none"
                strokeWidth={stroke}
                strokeDasharray={c}
                strokeDashoffset={offset}
                strokeLinecap="round"
                transform={`rotate(-90 ${cx} ${cy})`}
              />

              {/* Interactive draggable knob (when paused/adjusting) */}
              {isAdjustMode && focusTimer.secondsLeft > 0 && (
                <g className="focus-dial-knob" style={{ cursor: isDraggingDial ? "grabbing" : "grab" }}>
                  <circle cx={handleX} cy={handleY} r={14} className="focus-dial-knob-halo" />
                  <circle cx={handleX} cy={handleY} r={9.5} className="focus-dial-knob-core" />
                </g>
              )}
            </svg>

            <div className="focus-ring-content">
              <span className="focus-time-display">{formattedTime}</span>

              {isAdjustMode && focusTimer.secondsLeft > 0 && (
                <div className="focus-fine-steppers">
                  <button
                    type="button"
                    className="focus-fine-btn"
                    onClick={() => applyDialMinutes(currentMinsRounded - 1, true)}
                    disabled={currentMinsRounded <= MIN_DIAL_MINS}
                    title="Decrease 1 minute"
                    aria-label="Decrease 1 minute"
                  >
                    <Minus size={11} />
                  </button>
                  <span className="focus-status-tag">
                    {!hasExtended && focusTimer.extendedMinutes > 0 && focusTimer.sessionId
                      ? `Ext +${focusTimer.extendedMinutes}m ready`
                      : isLapTwo
                        ? `1h + ${activeDisplayMins - 60}m`
                        : `${totalMinutes}m dial`}
                  </span>
                  <button
                    type="button"
                    className="focus-fine-btn"
                    onClick={() => applyDialMinutes(currentMinsRounded + 1, true)}
                    disabled={currentMinsRounded >= MAX_DIAL_MINS}
                    title="Increase 1 minute"
                    aria-label="Increase 1 minute"
                  >
                    <Plus size={11} />
                  </button>
                </div>
              )}

              {(!isAdjustMode || focusTimer.secondsLeft <= 0) && (
                <span className="focus-status-tag">
                  {focusTimer.secondsLeft <= 0
                    ? "Completed & Ticked!"
                    : focusTimer.extendedMinutes > 0
                    ? `Extended (+${focusTimer.extendedMinutes}m)`
                    : "In session"}
                </span>
              )}

              {etaLabel && focusTimer.secondsLeft > 0 && (
                <span className="focus-eta-pill">Ends ~{etaLabel}</span>
              )}
            </div>
          </div>

          {isAdjustMode && focusTimer.secondsLeft > 0 && (
            <div className="focus-dial-helper-block">
              <span className="focus-dial-hint">
                Rotate the circle to set 1–120 min (or tap a preset)
              </span>
              <div className="focus-preset-row" role="group" aria-label="Quick duration presets">
                {DIAL_PRESETS.map((p) => {
                  const selected = currentMinsRounded === p && focusTimer.secondsLeft === p * 60;
                  return (
                    <button
                      key={p}
                      type="button"
                      className={`focus-preset-chip${selected ? " is-selected" : ""}`}
                      onClick={() => applyDialMinutes(p, true)}
                    >
                      {p}m
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {focusTimer.secondsLeft <= 0 && (
            <div className="focus-extend-card">
              <div className="focus-extend-head">
                <CheckCircle2 size={18} className="focus-extend-check" />
                <div>
                  <strong>Session Completed &amp; Step Ticked! 🎉</strong>
                  {hasExtended
                    ? <p>You've already extended once — stay consistent! 🌱</p>
                    : <p>Need a bit more time? Extend once:</p>}
                </div>
              </div>
              <div className="focus-extend-buttons">
                {EXTEND_OPTIONS.map((m) => (
                  <button
                    key={m}
                    type="button"
                    className={`focus-extend-chip${hasExtended ? " is-used" : ""}`}
                    onClick={() => handleExtend(m)}
                  >
                    +{m} min
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="focus-controls">
            <button
              type="button"
              className="icon-button focus-sub-btn"
              onClick={reset}
              title="Reset timer"
              aria-label="Reset timer"
            >
              <RotateCcw size={16} />
            </button>

            <button
              type="button"
              className="button button-primary focus-main-btn"
              onClick={togglePlay}
            >
              {focusTimer.running ? (
                <>
                  <Pause size={18} /> Pause
                </>
              ) : (
                <>
                  <Play size={18} />{" "}
                  {focusTimer.secondsLeft <= 0
                    ? "Start Again"
                    : focusTimer.secondsLeft === totalSeconds
                    ? "Start Focus"
                    : "Resume"}
                </>
              )}
            </button>

            <button
              type="button"
              className="icon-button focus-sub-btn"
              onClick={skip}
              title="Skip to next session"
              aria-label="Skip session"
            >
              <SkipForward size={16} />
            </button>
          </div>

          <AnimatePresence>
            {showMotivation && (
              <MotivationToast onClose={() => setShowMotivation(false)} />
            )}
          </AnimatePresence>
        </motion.div>
      </motion.div>
    </AnimatePresence>
  );
}
