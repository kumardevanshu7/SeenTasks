import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { AnimatePresence, motion } from "framer-motion";
import {
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  CheckSquare,
  Compass,
  Flame,
  Gift,
  GitBranch,
  Keyboard,
  ListTree,
  Lock,
  RotateCcw,
  Share2,
  Shield,
  ShieldCheck,
  Sparkles,
  SunMedium,
  Timer,
  Trash2,
  TrendingUp,
  Trophy,
} from "lucide-react";

const DEMO_HABIT_STEPS = [
  { id: "s1", title: "Morning Mobility", schedule: "Daily", color: "#fef3c7" },
  { id: "s2", title: "Read 15 Pages", schedule: "1d gap · Mon/Wed/Fri", color: "#e0f2fe" },
  { id: "s3", title: "Evening Review", schedule: "Weekdays (Mon–Fri)", color: "#dcfce7" },
];

function FlowModeAnimatedDemo() {
  const [mode, setMode] = useState("everyday");
  const [doneIds, setDoneIds] = useState(["s1"]);
  const [oneHrDone, setOneHrDone] = useState(false);

  const toggleStep = (id) => {
    setDoneIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const pct = Math.round((doneIds.length / DEMO_HABIT_STEPS.length) * 100);

  return (
    <div className="guide-demo-card">
      <div className="guide-demo-head">
        <div>
          <span className="guide-demo-eyebrow">Interactive Example</span>
          <h4>Everyday Habit Flow vs 1 Hr Work Focus</h4>
        </div>
        <div className="guide-demo-tabs" role="tablist" aria-label="Flow comparison demo">
          {[
            { id: "everyday", label: "Everyday Habits" },
            { id: "onehr", label: "1 Hr Work" },
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={mode === tab.id}
              className={`guide-demo-tab${mode === tab.id ? " is-active" : ""}`}
              onClick={() => setMode(tab.id)}
            >
              {mode === tab.id && (
                <motion.span
                  layoutId="guideFlowDemoPill"
                  className="guide-demo-tab-bg"
                  transition={{ type: "spring", stiffness: 380, damping: 30 }}
                />
              )}
              <span className="guide-demo-tab-label">{tab.label}</span>
            </button>
          ))}
        </div>
      </div>

      <AnimatePresence mode="wait">
        {mode === "everyday" ? (
          <motion.div
            key="everyday"
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            transition={{ duration: 0.2 }}
            className="guide-demo-body"
          >
            <div className="guide-demo-strip-row">
              {["Mon 1", "Tue 2", "Wed 3", "Thu 4", "Fri 5"].map((label, idx) => (
                <div key={label} className={`guide-demo-day${idx === 0 ? " is-today" : ""}`}>
                  <span>{label}</span>
                  <em>{idx % 2 === 0 ? "3 tasks" : "2 tasks"}</em>
                </div>
              ))}
            </div>

            <div className="guide-demo-progress-row">
              <div className="guide-demo-progress-bar">
                <motion.div
                  className="guide-demo-progress-fill"
                  animate={{ width: `${pct}%` }}
                  transition={{ type: "spring", stiffness: 240, damping: 24 }}
                />
              </div>
              <strong>{pct}% today</strong>
            </div>

            <div className="guide-demo-list">
              {DEMO_HABIT_STEPS.map((step) => {
                const checked = doneIds.includes(step.id);
                return (
                  <button
                    key={step.id}
                    type="button"
                    className={`guide-demo-step${checked ? " is-done" : ""}`}
                    onClick={() => toggleStep(step.id)}
                  >
                    <span className="guide-demo-check">
                      {checked && <Check size={12} />}
                    </span>
                    <span className="guide-demo-step-title">{step.title}</span>
                    <span className="guide-demo-step-pill" style={{ background: step.color }}>
                      {step.schedule}
                    </span>
                  </button>
                );
              })}
            </div>

            <p className="guide-demo-caption">
              Click any step above: Everyday Flows show future schedules on the horizontal calendar, support custom weekday/gap cadences, and unlock Habit Achievements only when you actually tick steps.
            </p>
          </motion.div>
        ) : (
          <motion.div
            key="onehr"
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            transition={{ duration: 0.2 }}
            className="guide-demo-body"
          >
            <div className="guide-demo-1hr-banner">
              <Timer size={16} />
              <span>Focused only on Today — no future date-strip clutter or habit streak pressure.</span>
            </div>

            <div className="guide-demo-list">
              <button
                type="button"
                className={`guide-demo-step${oneHrDone ? " is-done" : ""}`}
                onClick={() => setOneHrDone((v) => !v)}
              >
                <span className="guide-demo-check">
                  {oneHrDone && <Check size={12} />}
                </span>
                <span className="guide-demo-step-title">Deep Work Sprint: Ship Portfolio Case Study</span>
                <span className="guide-demo-1hr-chip">
                  <Timer size={12} /> {oneHrDone ? "60m Done" : "Start 1h"}
                </span>
              </button>
            </div>

            <p className="guide-demo-caption">
              <strong>1 Hr Work</strong> is built purely for today’s 60-minute focus sprints. Its completions log in Focus Analytics without mixing into your Everyday Habit calendar or badges.
            </p>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

function AchievementsWipeAnimatedDemo() {
  const [stage, setStage] = useState("active"); // "active" | "wiped" | "earned"
  const [pulseKey, setPulseKey] = useState(0);

  const badges =
    stage === "wiped"
      ? [{ id: "fresh-new-start", title: "Fresh new start", hint: "Clean slate after wipe out", fresh: true }]
      : stage === "earned"
      ? [
          { id: "fresh-new-start", title: "Fresh new start", hint: "Clean slate after wipe out", fresh: true },
          { id: "everyday-on", title: "Everyday on", hint: "First habit step done" },
          { id: "any-step", title: "First spark", hint: "1 Everyday step ticked" },
          { id: "first-win", title: "First win", hint: "Tab finished today" },
        ]
      : [
          { id: "any-step", title: "First spark", hint: "1 Everyday step ticked" },
          { id: "everyday-on", title: "Everyday on", hint: "First habit step done" },
        ];

  const triggerStage = (nextStage) => {
    setStage(nextStage);
    setPulseKey((k) => k + 1);
  };

  return (
    <div className="guide-demo-card">
      <div className="guide-demo-head">
        <div>
          <span className="guide-demo-eyebrow">Live Simulation</span>
          <h4>Completely Wipe Out &amp; “Fresh new start” Achievement</h4>
        </div>
        <div className="guide-demo-counter" key={pulseKey}>
          <motion.strong
            initial={{ scale: 0.85, opacity: 0.5 }}
            animate={{ scale: 1, opacity: 1 }}
            transition={{ type: "spring", stiffness: 320, damping: 20 }}
          >
            {badges.length}/250
          </motion.strong>
          <span>unlocked</span>
        </div>
      </div>

      <div className="guide-demo-actions-row">
        <button
          type="button"
          className={`button button-sm ${stage === "wiped" ? "button-primary" : "button-secondary"}`}
          onClick={() => triggerStage("wiped")}
        >
          <Trash2 size={13} /> Simulate Wipe Out
        </button>
        <button
          type="button"
          className={`button button-sm ${stage === "earned" ? "button-primary" : "button-secondary"}`}
          onClick={() => triggerStage("earned")}
        >
          <CheckCircle2 size={13} /> Tick Habit &amp; Win Tab
        </button>
        <button
          type="button"
          className="button button-sm button-ghost"
          onClick={() => triggerStage("active")}
        >
          <RotateCcw size={13} /> Reset Demo
        </button>
      </div>

      <AnimatePresence mode="wait">
        <motion.div
          key={stage}
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -10 }}
          transition={{ duration: 0.22 }}
          className="guide-demo-badge-grid"
        >
          {badges.map((b, i) => (
            <motion.div
              key={b.id}
              initial={{ opacity: 0, scale: 0.92 }}
              animate={{ opacity: 1, scale: 1 }}
              transition={{ delay: i * 0.05, type: "spring", stiffness: 300, damping: 22 }}
              className={`guide-demo-badge${b.fresh ? " is-fresh" : ""}`}
            >
              {b.fresh ? <Sparkles size={16} /> : <Trophy size={16} />}
              <div>
                <strong>{b.title}</strong>
                <span>{b.hint}</span>
              </div>
            </motion.div>
          ))}
        </motion.div>
      </AnimatePresence>

      <p className="guide-demo-caption">
        {stage === "wiped" &&
          "After a complete wipe out, old tasks and phantom setup badges stay cleared — only 1 clean badge (“Fresh new start”) is unlocked until you complete real habit steps."}
        {stage === "earned" &&
          "Once you actually tick steps and finish a tab on an Everyday habit flow, “Everyday on”, “First spark”, and “First win” unlock naturally."}
        {stage === "active" &&
          "Try clicking “Simulate Wipe Out” to see how SeenTasks keeps your fresh canvas clean with just “Fresh new start” (1/250)."}
      </p>
    </div>
  );
}

function TimerDialAnimatedDemo() {
  const [minutes, setMinutes] = useState(25);
  const [dragging, setDragging] = useState(false);
  const svgRef = useRef(null);
  const size = 180;
  const cx = size / 2;
  const cy = size / 2;
  const r = 72;
  const c = 2 * Math.PI * r;
  const angleDeg = (minutes > 60 ? minutes - 60 : minutes) * 6;
  const offset = c - (angleDeg / 360) * c;
  const rad = ((angleDeg - 90) * Math.PI) / 180;
  const hx = cx + r * Math.cos(rad);
  const hy = cy + r * Math.sin(rad);

  const updateFromPointer = (clientX, clientY) => {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect) return;
    const deg = ((Math.atan2(clientY - (rect.top + rect.height / 2), clientX - (rect.left + rect.width / 2)) * 180) / Math.PI + 90 + 360) % 360;
    const snapped = deg < 5 ? 60 : Math.max(1, Math.min(60, Math.round(deg / 6)));
    setMinutes(snapped);
  };

  return (
    <div className="guide-demo-card">
      <div className="guide-demo-head">
        <div>
          <span className="guide-demo-eyebrow">Interactive Preview</span>
          <h4>Try the Rotary Focus Dialer</h4>
        </div>
        <div className="guide-demo-actions-row">
          {[15, 25, 45, 60].map((p) => (
            <button
              key={p}
              type="button"
              className={`focus-preset-chip${minutes === p ? " is-selected" : ""}`}
              onClick={() => setMinutes(p)}
            >
              {p}m
            </button>
          ))}
        </div>
      </div>

      <div style={{ display: "flex", alignItems: "center", justifyContent: "center", padding: "6px 0" }}>
        <div className="focus-ring-stage" style={{ width: size, height: size, margin: 0 }}>
          <svg
            ref={svgRef}
            width={size}
            height={size}
            viewBox={`0 0 ${size} ${size}`}
            className="focus-dial-svg"
            style={{ cursor: dragging ? "grabbing" : "grab" }}
            onPointerDown={(e) => {
              svgRef.current?.setPointerCapture?.(e.pointerId);
              setDragging(true);
              updateFromPointer(e.clientX, e.clientY);
            }}
            onPointerMove={(e) => {
              if (dragging) updateFromPointer(e.clientX, e.clientY);
            }}
            onPointerUp={(e) => {
              setDragging(false);
              svgRef.current?.releasePointerCapture?.(e.pointerId);
            }}
          >
            <circle className="focus-ring-track" cx={cx} cy={cy} r={r} fill="none" strokeWidth={10} />
            <circle
              className={`focus-ring-val${dragging ? " is-instant" : ""}`}
              cx={cx}
              cy={cy}
              r={r}
              fill="none"
              strokeWidth={10}
              strokeDasharray={c}
              strokeDashoffset={offset}
              strokeLinecap="round"
              transform={`rotate(-90 ${cx} ${cy})`}
            />
            <circle cx={hx} cy={hy} r={8.5} className="focus-dial-knob-core" />
          </svg>
          <div className="focus-ring-content">
            <span className="focus-time-display" style={{ fontSize: 26 }}>
              {String(minutes).padStart(2, "0")}:00
            </span>
            <span className="focus-status-tag">{minutes} min focus</span>
          </div>
        </div>
      </div>

      <p className="guide-demo-caption">
        Drag around the circle above to preview rotating the dial. Inside the live Focus Timer modal, continuous rotation extends all the way up to <strong>120 minutes</strong> with ambient brown noise and wall-clock finish ETA.
      </p>
    </div>
  );
}

const GUIDE_SECTIONS = [
  { id: "philosophy", label: "The Philosophy", icon: <Sparkles size={16} /> },
  { id: "quicktasks", label: "Quick Tasks & Subtasks", icon: <CheckSquare size={16} /> },
  { id: "flows", label: "Follow Flows & 1 Hr Work", icon: <GitBranch size={16} /> },
  { id: "reports", label: "Report Cards & Heatmap", icon: <TrendingUp size={16} /> },
  { id: "achievements", label: "Achievements & Fresh Start", icon: <Trophy size={16} /> },
  { id: "timer", label: "Focus Timer & Audio", icon: <Timer size={16} /> },
  { id: "shortcuts", label: "Command Palette (Ctrl+K)", icon: <Keyboard size={16} /> },
  { id: "security", label: "One Password Security", icon: <Lock size={16} /> },
];

export default function GuidePage({ inApp = false }) {
  const [activeSection, setActiveSection] = useState("philosophy");
  const sections = GUIDE_SECTIONS;

  useEffect(() => {
    const els = GUIDE_SECTIONS.map((s) => document.getElementById(s.id)).filter(Boolean);
    if (!els.length || typeof IntersectionObserver === "undefined") return undefined;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top);
        if (visible[0]?.target?.id) {
          setActiveSection(visible[0].target.id);
        }
      },
      { rootMargin: "-15% 0px -65% 0px", threshold: 0.05 }
    );

    els.forEach((el) => observer.observe(el));
    return () => observer.disconnect();
  }, []);

  function scrollTo(id) {
    setActiveSection(id);
    const el = document.getElementById(id);
    if (el) {
      el.scrollIntoView({ behavior: "smooth", block: "start" });
    }
  }

  return (
    <div className="guide-page-container">
      {/* Top Hero Banner */}
      <motion.header
        className="guide-hero"
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.3 }}
      >
        <div className="guide-hero-nav">
          <Link to={inApp ? "/app" : "/"} className="workspace-back">
            <ArrowLeft size={15} /> {inApp ? "Back to workspace" : "Back to home"}
          </Link>
          <span className="guide-version-tag">SeenTasks Handbook · 2026 Edition</span>
        </div>

        <div className="guide-hero-content">
          <p className="eyebrow">The Official Guide &amp; Handbook</p>
          <h1>How to build calm, human momentum with SeenTasks</h1>
          <p className="guide-hero-lead">
            An editorial guide with interactive examples covering daily resets, Quick Tasks, Follow Flows, 1 Hr Work focus sprints, and earning all 250 achievements cleanly.
          </p>

          <div className="guide-hero-meta">
            <span>📖 7 min read</span>
            <span>·</span>
            <span>✨ Interactive animated demos</span>
            <span>·</span>
            <span>🌱 Updated for 2026</span>
          </div>
        </div>
      </motion.header>

      {/* Main Content Layout with Sticky Sidebar */}
      <div className="guide-main-grid">
        {/* Sticky Table of Contents */}
        <aside className="guide-toc-sidebar">
          <div className="guide-toc-card">
            <h4>Contents</h4>
            <nav className="guide-toc-nav">
              {sections.map((s) => (
                <button
                  key={s.id}
                  type="button"
                  className={`guide-toc-link${activeSection === s.id ? " is-active" : ""}`}
                  onClick={() => scrollTo(s.id)}
                >
                  <span className="guide-toc-icon">{s.icon}</span>
                  <span>{s.label}</span>
                </button>
              ))}
            </nav>

            <div className="guide-toc-cta">
              <p>Ready to try?</p>
              <Link to="/app" className="button button-primary guide-cta-btn">
                Open App <Sparkles size={14} />
              </Link>
            </div>
          </div>
        </aside>

        {/* Editorial Body Articles */}
        <main className="guide-article-body">
          {/* Section 1: The Philosophy */}
          <motion.section
            id="philosophy"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <Sparkles size={14} /> Philosophy
            </div>
            <h2>1. Why Midnight Resets Create True Momentum</h2>
            <p>
              Traditional task apps act like endless digital storage lockers: tasks pile up over weeks, overdue red numbers generate guilt, and opening your app causes anxiety rather than clarity.
            </p>
            <p>
              <strong>SeenTasks is built on the philosophy of the Human Daily Reset.</strong> Every day at 12:00 AM midnight, the slate is gently wiped clean. Unfinished Everyday steps roll into a calm report card instead of haunting your morning, so each sunrise begins with clarity.
            </p>

            <div className="guide-callout-card">
              <div className="guide-callout-head">
                <ShieldCheck size={18} className="callout-icon" />
                <strong>The 3 SeenTasks Principles</strong>
              </div>
              <ul>
                <li><strong>1. Intentional Speed:</strong> Pick 3–5 things that truly matter today instead of writing 40 tasks you will never finish.</li>
                <li><strong>2. Guilt-Free Rest:</strong> Two monthly Streak Shields protect your momentum when you take deliberate rest days.</li>
                <li><strong>3. Separate Modes:</strong> Keep repeating <em>Everyday Habit Flows</em> clean and distinct from today-only <em>1 Hr Work</em> focus sprints.</li>
              </ul>
            </div>
          </motion.section>

          {/* Section 2: Quick Tasks & Subtasks */}
          <motion.section
            id="quicktasks"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <CheckSquare size={14} /> Checklist &amp; Steps
            </div>
            <h2>2. Quick Tasks, Workspaces &amp; Micro-Steps</h2>
            <p>
              Quick Tasks is your primary daily workspace. Example workflow: create a workspace called <em>Client Work</em>, attach a colored label like <em>Urgent</em>, and break each task into 2–3 micro-steps.
            </p>

            <div className="guide-feature-grid">
              <div className="guide-feature-box">
                <h4><ListTree size={16} /> Micro-Steps (Subtasks)</h4>
                <p>
                  Click the <strong>ListTree icon</strong> on any task row to expand an inline checklist (e.g. “Draft invoice”, “Verify GST”, “Send email”). A live progress counter (<code>2/3 steps</code>) keeps momentum visible.
                </p>
              </div>

              <div className="guide-feature-box">
                <h4><Calendar size={16} /> Cross-Day Due Dates</h4>
                <p>
                  When you set a future due date (e.g. created on Nov 18, due Nov 24), the task stays <strong>active across every intermediate day</strong> without hurting your daily score before its deadline.
                </p>
              </div>

              <div className="guide-feature-box">
                <h4><Compass size={16} /> Workspaces &amp; Categorized Colors</h4>
                <p>
                  Organize tasks across workspaces (<em>Personal</em>, <em>Client Work</em>, <em>Health</em>) with 20+ categorized pastel colors and Notion-style bullet notes inside task descriptions.
                </p>
              </div>
            </div>
          </motion.section>

          {/* Section 3: Follow Flows & 1 Hr Work */}
          <motion.section
            id="flows"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <GitBranch size={14} /> Daily Routines &amp; Deep Focus
            </div>
            <h2>3. Follow Flows, Weekday Cadence &amp; 1 Hr Work</h2>
            <p>
              <strong>Follow Flows</strong> organize repeating habits, step-by-step projects, and focused 1-hour work sprints — each with its own clear boundary:
            </p>
            <ul>
              <li><strong>Everyday Flows (Daily / Gap / Specific Weekdays):</strong> Choose <em>Daily</em>, <em>Alternate (1d gap)</em>, or multi-select exact days like <em>Mon, Wed, Fri</em>. Use the horizontal date strip calendar to preview upcoming tasks for any future date.</li>
              <li><strong>1 Hr Work Focus:</strong> Designed strictly for today’s 60-minute deep-work sprints. There is no future date-strip clutter and it never mixes into Habit Streaks or Everyday Achievements.</li>
              <li><strong>One-Time Sequences:</strong> Linear milestone paths that unlock phase by phase — ideal for launches, exams, or travel checklists.</li>
            </ul>

            <FlowModeAnimatedDemo />
          </motion.section>

          {/* Section 4: Report Cards & GPA */}
          <motion.section
            id="reports"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <TrendingUp size={14} /> Analytics &amp; Grades
            </div>
            <h2>4. School-Style Report Cards &amp; 365-Day Heatmap</h2>
            <p>
              Every morning, your previous day’s Everyday completion percentage turns into a letter grade (<strong>A+ to F</strong>). Example: finishing 100% of mandatory steps earns an <strong>A+</strong>, while finishing optional bonus tasks adds extra credit.
            </p>
            <div className="guide-feature-grid">
              <div className="guide-feature-box">
                <h4><Flame size={16} /> Streak Shields</h4>
                <p>
                  You receive 2 monthly Streak Shields. If travel or a busy day stops you from completing a tab, activate a Shield to keep your multi-day streak alive without cheating.
                </p>
              </div>
              <div className="guide-feature-box">
                <h4><Share2 size={16} /> Shareable Report Card</h4>
                <p>
                  Click <strong>Share Card</strong> on any daily report to generate a crisp summary image ready to download or share directly with accountability partners.
                </p>
              </div>
            </div>
          </motion.section>

          {/* Section 5: Achievements & Fresh New Start */}
          <motion.section
            id="achievements"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <Trophy size={14} /> Milestones &amp; Resets
            </div>
            <h2>5. 250 Achievements, Custom Rewards &amp; “Fresh new start”</h2>
            <p>
              SeenTasks includes <strong>250 Everyday achievements</strong> across 9 categories: Steps, Tab Wins, Daily Sweeps, Streaks, Tab Loyalty, Iron Tab, Grades, Reports, and Setup &amp; Reset. Badges only unlock from genuine progress — never prematurely when creating an empty flow.
            </p>

            <AchievementsWipeAnimatedDemo />

            <div className="guide-feature-grid">
              <div className="guide-feature-box">
                <h4><Trash2 size={16} /> Completely Wipe Out → Fresh new start</h4>
                <p>
                  In <strong>Settings → Reset &amp; Refresh App</strong>, clicking <em>Completely Wipe Out</em> clears all old tasks, flows, reports, and resets the timer cleanly, unlocking only the <strong>Fresh new start (1/250)</strong> badge.
                </p>
              </div>
              <div className="guide-feature-box">
                <h4><SunMedium size={16} /> Shift on Today (Keep Tasks)</h4>
                <p>
                  Want a clean Day 1 without losing tasks? <em>Shift on Today</em> moves incomplete past items onto today’s list and purges old clutter while preserving active work.
                </p>
              </div>
              <div className="guide-feature-box">
                <h4><Gift size={16} /> Custom Milestone Rewards</h4>
                <p>
                  Tap any locked or unlocked badge on the <Link to="/app/achievements">Achievements page</Link> to attach a personal reward (e.g. <em>“Week warrior → Order specialty iced coffee”</em>).
                </p>
              </div>
              <div className="guide-feature-box">
                <h4><Shield size={16} /> Unique-Day Accuracy</h4>
                <p>
                  Multi-day badges like <em>Two perfects</em> or <em>Two A’s</em> count unique calendar days — so running two Everyday flows on the same day never double-counts.
                </p>
              </div>
            </div>
          </motion.section>

          {/* Section 6: Focus Timer */}
          <motion.section
            id="timer"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <Timer size={14} /> Deep Work
            </div>
            <h2>6. Rotary Dialer Focus Timer &amp; Ambient Audio</h2>
            <p>
              Set exact focus lengths from <strong>1 to 120 minutes</strong> by rotating the circular clock dial — or tap presets (<code>5m · 15m · 25m · 45m · 60m · 90m</code>) and watch the live finish time (<code>Ends ~HH:MM</code>).
            </p>
            <ul>
              <li><strong>Rotary Circular Dialer:</strong> Grab and drag the circular handle around the 60-tick dial (keep turning past 60m for Lap 2 up to 120m!), or use <code>− / +</code> buttons and arrow keys.</li>
              <li><strong>Ambient Brown Noise &amp; Intention:</strong> Toggle soothing offline brown noise via the Headphones button and label custom sessions right inside the timer modal.</li>
              <li><strong>Minimizable Floating Pill:</strong> Minimize the timer into a floating bottom-right pill while navigating workspaces, and extend by <code>+10m</code>–<code>+50m</code> once a session finishes.</li>
            </ul>
            <TimerDialAnimatedDemo />
          </motion.section>

          {/* Section 7: Command Palette */}
          <motion.section
            id="shortcuts"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <Keyboard size={14} /> Power Users
            </div>
            <h2>7. Command Palette (<code>Ctrl + K</code> / <code>Cmd + K</code>)</h2>
            <p>
              Navigate every workspace, flow, or report across SeenTasks without lifting your hands from the keyboard:
            </p>

            <table className="guide-shortcut-table">
              <thead>
                <tr>
                  <th>Shortcut</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td><kbd>Ctrl + K</kbd> or <kbd>Cmd + K</kbd></td>
                  <td>Open Global Command Palette from any screen</td>
                </tr>
                <tr>
                  <td><code>+ task title</code> in Command Palette</td>
                  <td>Instantly create a new Quick Task</td>
                </tr>
                <tr>
                  <td><kbd>G</kbd> then <kbd>Q</kbd></td>
                  <td>Jump to Quick Tasks</td>
                </tr>
                <tr>
                  <td><kbd>G</kbd> then <kbd>F</kbd></td>
                  <td>Jump to Follow Flows</td>
                </tr>
                <tr>
                  <td><kbd>G</kbd> then <kbd>R</kbd></td>
                  <td>Jump to Daily Reports</td>
                </tr>
                <tr>
                  <td><kbd>G</kbd> then <kbd>A</kbd></td>
                  <td>Jump to Productivity Analytics</td>
                </tr>
                <tr>
                  <td><kbd>Esc</kbd></td>
                  <td>Close any active modal or command palette</td>
                </tr>
              </tbody>
            </table>
          </motion.section>

          {/* Section 8: One Password Security */}
          <motion.section
            id="security"
            className="guide-section"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.28 }}
          >
            <div className="guide-section-badge">
              <Lock size={14} /> Security
            </div>
            <h2>8. Zero Plain-Text Security with One Password</h2>
            <p>
              To protect you from accidental bulk deletions or workspace resets, SeenTasks uses the <strong>One Password Security Question</strong>.
            </p>
            <p>
              Your answer is cryptographically hashed before storage. Destructive actions like <em>Batch Delete</em>, <em>Shift on Today</em>, and <em>Completely Wipe Out</em> require confirming your answer so nothing is wiped by mistake.
            </p>
          </motion.section>
        </main>
      </div>
    </div>
  );
}
