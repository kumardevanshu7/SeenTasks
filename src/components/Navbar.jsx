import { useEffect, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import { BookOpen, Check, CheckSquare, ChevronDown, ClipboardList, Command, Copy, GitBranch, LogOut, Mail, Menu, Plus, Settings, Smartphone, Timer, Trash2, TrendingUp, Users, X } from "lucide-react";
import { useTaskStore } from "../store/useTaskStore";
import { useAuth } from "../hooks/useAuth";
import Logo from "./Logo";
import FocusTimerModal from "./FocusTimerModal";
import { todayKey } from "../lib/date";
import { flowProgress, is1HrWorkFlow } from "../lib/flowService";
import { prefetchRoute } from "../lib/prefetchRoute";

function warm(path) {
  prefetchRoute(path);
}

export default function Navbar() {
  const [open, setOpen] = useState(false);
  const [timerOpen, setTimerOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [emailCopied, setEmailCopied] = useState(false);

  useEffect(() => {
    const onOpenTimer = () => setTimerOpen(true);
    window.addEventListener("open-focus-timer", onOpenTimer);
    return () => window.removeEventListener("open-focus-timer", onOpenTimer);
  }, []);
  const navigate = useNavigate();
  const location = useLocation();
  const { user, profile, signOut } = useAuth();
  const binCount = useTaskStore((state) => state.getBinTasks().length);
  const quickOpenCount = useTaskStore(
    (state) => state.quickTasks.filter((t) => t.dateKey === todayKey() && !t.done).length
  );
  const followFlows = useTaskStore((state) => state.followFlows) || [];
  const addFollowFlow = useTaskStore((state) => state.addFollowFlow);
  const oneHourFlow = followFlows.find((f) => is1HrWorkFlow(f));
  const oneHourOpenCount = oneHourFlow
    ? (oneHourFlow.steps || []).filter((s) => s.dateKey === todayKey() && !s.done).length
    : 0;
  const focusTimer = useTaskStore((s) => s.focusTimer);
  const is1HrTimerRunning = Boolean(
    focusTimer?.running &&
    (focusTimer?.flowId === oneHourFlow?.id || (!focusTimer?.flowId && focusTimer?.taskId))
  );

  const flowActiveCount = followFlows.filter((f) => {
    if (is1HrWorkFlow(f)) return false;
    const p = flowProgress(f, todayKey());
    return p.total > 0 && p.done < p.total;
  }).length;

  const is1HrActive = Boolean(
    oneHourFlow?.id
      ? location.pathname === `/app/flows/${oneHourFlow.id}` || location.pathname === "/app/1hr"
      : location.pathname === "/app/1hr"
  );
  const isFlowsActive = location.pathname.startsWith("/app/flows") && !is1HrActive;

  function handleOneHourClick(e) {
    setOpen(false);
    let target = (followFlows || []).find((f) => is1HrWorkFlow(f));
    if (!target) {
      e.preventDefault();
      target = addFollowFlow({
        name: "1 Hr Work",
        color: "amber",
        repeat: "daily",
        anyOrder: true,
        is1HrWork: true,
      });
      if (target?.id) {
        navigate(`/app/flows/${target.id}`);
      }
    }
  }
  const connectionCount = useTaskStore((state) => state.connections.length);
  const requestCount = useTaskStore((state) => state.incomingRequests.length);
  const displayName = profile?.displayName || user?.displayName || "Your workspace";
  const username = profile?.username ? `@${profile.username}` : "Personal focus system";
  const userEmail = user?.email || profile?.email || "";
  const initial = displayName.charAt(0).toUpperCase();

  async function handleCopyEmail(e) {
    e.stopPropagation();
    if (!userEmail) return;
    try {
      await navigator.clipboard.writeText(userEmail);
      setEmailCopied(true);
      window.setTimeout(() => setEmailCopied(false), 1800);
    } catch {
      // Ignore clipboard permission failure
    }
  }

  const linkClass = ({ isActive }) => `side-link${isActive ? " side-link-active" : ""}`;
  const warmProps = (path) => ({
    onPointerEnter: () => warm(path),
    onFocus: () => warm(path),
    onTouchStart: () => warm(path),
  });

  function openComposer() {
    warm("/app");
    navigate("/app");
    setOpen(false);
    window.setTimeout(() => window.dispatchEvent(new CustomEvent("focus-quick-task-input")), 0);
  }

  async function handleSignOut() {
    await signOut();
    navigate("/");
  }

  return (
    <>
      <header className="mobile-header">
        <button className="icon-button" onClick={() => setOpen(true)} aria-label="Open navigation"><Menu size={19} /></button>
        <Link className="mobile-brand" to="/app" {...warmProps("/app")}><Logo size={22} /> SeenTasks</Link>
        <button className="icon-button icon-button-coral" onClick={openComposer} aria-label="Add task"><Plus size={19} /></button>
      </header>

      {open && <button className="sidebar-backdrop" onClick={() => setOpen(false)} aria-label="Close navigation" />}
      <aside className={`sidebar${open ? " sidebar-open" : ""}`}>
        <div className="sidebar-top">
          <Link className="brand" to="/app" onClick={() => setOpen(false)} {...warmProps("/app")}><Logo size={26} /><span>SeenTasks</span></Link>
          <button className="sidebar-close" onClick={() => setOpen(false)} aria-label="Close navigation"><X size={18} /></button>
        </div>

        <div className="profile-card-wrap">
          <button
            type="button"
            className={`profile-card profile-card-btn${profileOpen ? " is-open" : ""}`}
            onClick={() => setProfileOpen((v) => !v)}
            aria-expanded={profileOpen}
            title="Click to see signed-in email"
          >
            {user?.photoURL ? <img className="avatar avatar-photo" src={user.photoURL} alt="" referrerPolicy="no-referrer" decoding="async" /> : <span className="avatar">{initial}</span>}
            <span className="profile-copy"><strong title={displayName}>{displayName}</strong><small title={username}>{username}</small></span>
            <ChevronDown size={15} className={`profile-chevron${profileOpen ? " is-open" : ""}`} aria-hidden="true" />
          </button>

          {profileOpen && (
            <div className="profile-email-panel" role="region" aria-label="Account email">
              <div className="profile-email-label">
                <Mail size={13} />
                <span>Signed-in email</span>
              </div>
              <div className="profile-email-row">
                <span className="profile-email-value" title={userEmail || "No email available"}>
                  {userEmail || "No email linked"}
                </span>
                {userEmail && (
                  <button
                    type="button"
                    className="profile-email-copy"
                    onClick={handleCopyEmail}
                    aria-label="Copy email"
                    title="Copy email"
                  >
                    {emailCopied ? <Check size={13} /> : <Copy size={13} />}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>

        <button className="add-task-button" onClick={openComposer}><Plus size={17} /> Add task</button>

        <button
          type="button"
          className="side-cmd-btn"
          onClick={() => {
            setOpen(false);
            window.dispatchEvent(new CustomEvent("open-command-palette"));
          }}
          title="Open Command Palette (Ctrl+K)"
        >
          <Command size={14} />
          <span>Search & actions</span>
          <kbd>Ctrl K</kbd>
        </button>

        <nav className="side-nav" aria-label="Main navigation">
          <NavLink to="/app" end className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app")}><CheckSquare size={17} /><span>Quick tasks</span>{quickOpenCount > 0 && <em>{quickOpenCount}</em>}</NavLink>
          <NavLink
            to={oneHourFlow?.id ? `/app/flows/${oneHourFlow.id}` : "/app/1hr"}
            className={`side-link${is1HrActive ? " side-link-active" : ""}`}
            onClick={handleOneHourClick}
            {...warmProps(oneHourFlow?.id ? `/app/flows/${oneHourFlow.id}` : "/app/flows")}
          >
            <Timer size={17} />
            <span>1 Hour Task</span>
            {is1HrTimerRunning ? (
              <em className="em-live" title="1-Hour timer is actively running!">Live</em>
            ) : (
              oneHourOpenCount > 0 && <em>{oneHourOpenCount}</em>
            )}
          </NavLink>
          <NavLink
            to="/app/sep-1hr"
            className={linkClass}
            onClick={() => setOpen(false)}
            {...warmProps("/app/sep-1hr")}
          >
            <Smartphone size={17} />
            <span>Sep 1 hr</span>
          </NavLink>
          <NavLink
            to="/app/flows"
            className={`side-link${isFlowsActive ? " side-link-active" : ""}`}
            onClick={() => setOpen(false)}
            {...warmProps("/app/flows")}
          >
            <GitBranch size={17} />
            <span>Follow Flow</span>
            {flowActiveCount > 0 && <em>{flowActiveCount}</em>}
          </NavLink>
          <NavLink to="/app/reports" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/reports")}><ClipboardList size={17} /><span>Report</span></NavLink>
          <NavLink to="/app/analytics" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/analytics")}><TrendingUp size={17} /><span>Analytics</span></NavLink>
          <NavLink to="/app/guide" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/guide")}><BookOpen size={17} /><span>Guide</span></NavLink>

          <NavLink to="/app/bin" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/bin")}><Trash2 size={17} /><span>Abort bin</span>{binCount > 0 && <em>{binCount}</em>}</NavLink>
          <NavLink to="/app/team" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/team")}><Users size={17} /><span>Organization</span>{requestCount > 0 ? <em className="em-alert">{requestCount}</em> : connectionCount > 0 && <em>{connectionCount}</em>}</NavLink>
          <NavLink to="/app/settings" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/settings")}><Settings size={17} /><span>Settings</span></NavLink>
          <NavLink to="/app/explore" className={linkClass} onClick={() => setOpen(false)} {...warmProps("/app/explore")}>
            <img className="nav-brand-icon" src="/arigato-single-logo.png" alt="" width={17} height={17} decoding="async" /><span>Explore Arigato Labs</span>
          </NavLink>
        </nav>

        <div className="sidebar-label">SeenTasks</div>
        <div className="sidebar-about">
          <p>
            Quick tasks, Follow Flow, and daily report cards — built at{" "}
            <strong>Arigato Labs</strong> by <strong>Kumar Devanshu</strong>.
          </p>
        </div>

        <div className="sidebar-footer firebase-footer">
          <div className="firebase-status"><span className="status-dot" /><span><strong>Google secured</strong><small>Firebase authentication active</small></span></div>
          <button className="sidebar-signout" onClick={handleSignOut}><LogOut size={15} /> Sign out</button>
        </div>
      </aside>

      <FocusTimerModal open={timerOpen} onClose={() => setTimerOpen(false)} />
    </>
  );
}
