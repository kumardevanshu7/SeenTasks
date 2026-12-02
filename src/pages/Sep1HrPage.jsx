import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import QRCode from "qrcode";
import {
  Check,
  Copy,
  Download,
  Eye,
  EyeOff,
  FolderOpen,
  KeyRound,
  QrCode,
  RefreshCw,
  ShieldCheck,
  ShieldOff,
  Smartphone,
  Timer,
  ArrowRight,
  Info,
} from "lucide-react";
import { useAuth } from "../hooks/useAuth";
import { useTaskStore } from "../store/useTaskStore";
import { activeFlowSteps, flowProgress, formatCarriedFromLabel, is1HrWorkFlow } from "../lib/flowService";
import { todayKey } from "../lib/date";
import {
  SEP_1HR_APK_URL,
  SEP_1HR_APP_META,
  createSep1HrPairing,
  listenSep1HrConfig,
  probeSep1HrApk,
  revokeSep1HrPairing,
} from "../lib/sep1HrService";

function formatIsoTime(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString([], {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatBytes(bytes) {
  if (!bytes || bytes <= 0) return "";
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export default function Sep1HrPage() {
  const { user } = useAuth();
  const followFlows = useTaskStore((s) => s.followFlows);
  const focusHistory = useTaskStore((s) => s.focusHistory);
  const focusTimer = useTaskStore((s) => s.focusTimer);
  const pausedTaskTimers = useTaskStore((s) => s.pausedTaskTimers) || {};

  const [configState, setConfigState] = useState({ uid: null, data: null });
  const [pairing, setPairing] = useState(null);
  const [qrDataUrl, setQrDataUrl] = useState("");
  const [busy, setBusy] = useState(false);
  const [revoking, setRevoking] = useState(false);
  const [error, setError] = useState("");
  const [copiedField, setCopiedField] = useState("");
  const [showRawHash, setShowRawHash] = useState(false);
  const [apkInfo, setApkInfo] = useState({ checked: false, available: false, bytes: 0 });

  useEffect(() => {
    let alive = true;
    probeSep1HrApk().then((res) => {
      if (alive) setApkInfo({ checked: true, ...res });
    });
    return () => {
      alive = false;
    };
  }, []);

  useEffect(() => {
    if (!user?.uid) return () => {};
    const uid = user.uid;
    const unsub = listenSep1HrConfig(
      uid,
      (data) => setConfigState({ uid, data }),
      () => setConfigState((prev) => ({ uid, data: prev.uid === uid ? prev.data : null }))
    );
    return unsub;
  }, [user?.uid]);

  const config = user?.uid && configState.uid === user.uid ? configState.data : null;
  const configLoaded = !user?.uid || configState.uid === user.uid;

  const oneHourFlow = useMemo(
    () => (Array.isArray(followFlows) ? followFlows.find((f) => is1HrWorkFlow(f)) : null) || null,
    [followFlows]
  );

  const today = todayKey();
  const oneHourSteps = useMemo(
    () => (oneHourFlow ? activeFlowSteps(oneHourFlow, today) : []),
    [oneHourFlow, today]
  );
  const oneHourProgress = useMemo(
    () => (oneHourFlow ? flowProgress(oneHourFlow, today) : { done: 0, total: 0, pct: 0 }),
    [oneHourFlow, today]
  );
  const recentOneHourSessions = useMemo(
    () => (Array.isArray(focusHistory) ? focusHistory.filter((s) => s.mode === "oneHour").slice(0, 4) : []),
    [focusHistory]
  );

  const isActive = Boolean(config?.active && config?.activeHashDigest);

  const copyText = async (key, text) => {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
      setCopiedField(key);
      window.setTimeout(() => setCopiedField(""), 1800);
    } catch {
      setError("Clipboard permission denied — copy manually from the field.");
    }
  };

  const handleCreateHash = async () => {
    if (!user?.uid || busy) return;
    setBusy(true);
    setError("");
    try {
      const next = await createSep1HrPairing(user, config);
      const url = await QRCode.toDataURL(next.qrText, {
        width: 340,
        margin: 2,
        errorCorrectionLevel: "M",
        color: {
          dark: "#141413",
          light: "#ffffff",
        },
      });
      setPairing(next);
      setQrDataUrl(url);
      setShowRawHash(false);
    } catch (err) {
      setError(err?.message || "Failed to generate new hash value.");
    } finally {
      setBusy(false);
    }
  };

  const handleRevoke = async () => {
    if (!user?.uid || revoking) return;
    setRevoking(true);
    setError("");
    try {
      await revokeSep1HrPairing(user.uid);
      setPairing(null);
      setQrDataUrl("");
    } catch (err) {
      setError(err?.message || "Could not revoke paired access.");
    } finally {
      setRevoking(false);
    }
  };

  return (
    <section className="page sep1hr-page">
      <header className="sep1hr-header">
        <div>
          <p className="eyebrow">SEPARATE 1-HOUR WORK COMPANION</p>
          <h1>Sep 1 hr</h1>
          <p className="sep1hr-lead">
            Install the standalone <strong>Seen 1hr</strong> Android app for distraction-free 1-hour
            focus sessions on your phone — pair it with a hash &amp; QR code to keep your{" "}
            <strong>1 Hr Work</strong> tasks and focus log in live sync.
          </p>
        </div>

        <div className={`sep1hr-status-pill ${isActive ? "is-active" : "is-idle"}`}>
          {isActive ? <ShieldCheck size={16} /> : <Smartphone size={16} />}
          <div>
            <strong>
              {!configLoaded
                ? "Checking status…"
                : isActive
                  ? config?.deviceName
                    ? `Paired · ${config.deviceName}`
                    : "Pairing hash active"
                  : config?.revokedAt
                    ? "Access revoked"
                    : "Not paired yet"}
            </strong>
            <small>
              {isActive && config?.lastSyncedAt
                ? `Last mobile sync ${formatIsoTime(config.lastSyncedAt)}`
                : isActive && config?.rotatedAt
                  ? `Created ${formatIsoTime(config.rotatedAt)}`
                  : "Generate a hash QR below to connect phone"}
            </small>
          </div>
        </div>
      </header>

      {error && (
        <div className="sep1hr-alert" role="alert">
          {error}
        </div>
      )}

      <div className="sep1hr-grid">
        {/* Left Card: Create Hash Value & Scan QR */}
        <article className="sep1hr-card sep1hr-qr-card">
          <div className="sep1hr-card-head">
            <div className="sep1hr-card-icon">
              <QrCode size={18} />
            </div>
            <div>
              <h2>QR Login &amp; Hash Key</h2>
              <p>
                Create a new secret hash to generate a QR code. Scanning it in <strong>Seen 1hr</strong>{" "}
                signs you into <strong>{user?.email || "your account"}</strong>.
              </p>
            </div>
          </div>

          <div className="sep1hr-actions-row">
            <button
              type="button"
              className="button button-primary sep1hr-create-btn"
              onClick={handleCreateHash}
              disabled={busy}
            >
              {busy ? <RefreshCw size={16} className="spin" /> : <KeyRound size={16} />}
              <span>{isActive ? "Create new hash value" : "Create new hash value"}</span>
            </button>

            {isActive && (
              <button
                type="button"
                className="button button-secondary sep1hr-revoke-btn"
                onClick={handleRevoke}
                disabled={revoking}
              >
                <ShieldOff size={15} />
                <span>{revoking ? "Revoking…" : "Revoke phone access"}</span>
              </button>
            )}
          </div>

          {pairing && qrDataUrl ? (
            <div className="sep1hr-qr-stage">
              <div className="sep1hr-qr-frame">
                <img
                  src={qrDataUrl}
                  alt="Seen 1hr pairing QR code"
                  width={236}
                  height={236}
                />
                <span className="sep1hr-qr-caption">Scan inside Seen 1hr mobile app</span>
              </div>

              <div className="sep1hr-hash-meta">
                <div className="sep1hr-field-block">
                  <div className="sep1hr-field-label">
                    <span>Active hash value</span>
                    <button
                      type="button"
                      className="sep1hr-inline-toggle"
                      onClick={() => setShowRawHash((v) => !v)}
                    >
                      {showRawHash ? <EyeOff size={13} /> : <Eye size={13} />}
                      <span>{showRawHash ? "Hide" : "Reveal"}</span>
                    </button>
                  </div>
                  <div className="sep1hr-code-box">
                    <code>{showRawHash ? pairing.hash : pairing.hashPreview}</code>
                    <button
                      type="button"
                      className="sep1hr-copy-btn"
                      onClick={() => copyText("hash", pairing.hash)}
                      title="Copy raw hash value"
                    >
                      {copiedField === "hash" ? <Check size={14} /> : <Copy size={14} />}
                      <span>{copiedField === "hash" ? "Copied" : "Copy hash"}</span>
                    </button>
                  </div>
                </div>

                <div className="sep1hr-field-block">
                  <div className="sep1hr-field-label">
                    <span>Manual pairing code (if not scanning QR camera)</span>
                  </div>
                  <div className="sep1hr-code-box">
                    <code className="sep1hr-truncate">{pairing.pairingCode}</code>
                    <button
                      type="button"
                      className="sep1hr-copy-btn"
                      onClick={() => copyText("pair", pairing.pairingCode)}
                      title="Copy full pairing code for manual paste"
                    >
                      {copiedField === "pair" ? <Check size={14} /> : <Copy size={14} />}
                      <span>{copiedField === "pair" ? "Copied" : "Copy code"}</span>
                    </button>
                  </div>
                </div>

                <p className="sep1hr-security-note">
                  Only the SHA-256 hash digest is saved in Firestore. Creating a new hash immediately
                  signs out older phones when they next sync.
                </p>
              </div>
            </div>
          ) : isActive ? (
            <div className="sep1hr-connected-card">
              <div className="sep1hr-connected-top">
                <div className="sep1hr-connected-device">
                  <span className="sep1hr-connected-icon">
                    <Smartphone size={18} />
                  </span>
                  <div>
                    <strong>{config?.deviceName || "Seen 1hr Mobile"}</strong>
                    <small>{user?.email || "Connected account"}</small>
                  </div>
                </div>
                <span className="sep1hr-live-badge">
                  <span className="sep1hr-live-dot" />
                  Connected
                </span>
              </div>

              <div className="sep1hr-connected-grid">
                <div className="sep1hr-connected-stat">
                  <span>Last mobile sync</span>
                  <strong>
                    {config?.lastSyncedAt ? formatIsoTime(config.lastSyncedAt) : "Waiting for sync…"}
                  </strong>
                </div>
                <div className="sep1hr-connected-stat">
                  <span>Active hash key</span>
                  <code>{config?.hashPreview || "Encrypted"}</code>
                </div>
                <div className="sep1hr-connected-stat">
                  <span>Paired / rotated</span>
                  <strong>{formatIsoTime(config?.rotatedAt)}</strong>
                </div>
                <div className="sep1hr-connected-stat">
                  <span>Live timer</span>
                  <strong>
                    {focusTimer?.running
                      ? `Running (${String(Math.floor((focusTimer.secondsLeft || 0) / 60)).padStart(2, "0")}:${String((focusTimer.secondsLeft || 0) % 60).padStart(2, "0")})`
                      : focusTimer?.active
                        ? `Paused (${String(Math.floor((focusTimer.secondsLeft || 0) / 60)).padStart(2, "0")}:${String((focusTimer.secondsLeft || 0) % 60).padStart(2, "0")})`
                        : "Idle"}
                  </strong>
                </div>
              </div>

              <p className="sep1hr-security-note">
                Your phone is actively synced with this key. Click <strong>Create new hash value</strong>{" "}
                above only if you want to pair another device or generate a fresh QR.
              </p>
            </div>
          ) : (
            <div className="sep1hr-qr-placeholder">
              <div className="sep1hr-placeholder-box">
                <QrCode size={34} />
                <strong>No active QR shown</strong>
                <p>
                  Click &apos;Create new hash value&apos; above to mint your secret pairing hash and
                  display your scannable QR code.
                </p>
              </div>
            </div>
          )}
        </article>

        {/* Right Card: Download APK & Setup Guide */}
        <article className="sep1hr-card sep1hr-apk-card">
          <div className="sep1hr-card-head">
            <div className="sep1hr-card-icon sep1hr-card-icon-dark">
              <Smartphone size={18} />
            </div>
            <div>
              <h2>Seen 1hr Android App</h2>
              <p>
                Built exclusively for the <strong>1 Hr Work</strong> workflow — today&apos;s queue,
                circular 60-minute timer, suggestions, and live Firebase sync.
              </p>
            </div>
          </div>

          <div className="sep1hr-apk-box">
            <div className="sep1hr-apk-meta">
              <div className="sep1hr-apk-badge">APK</div>
              <div>
                <strong>{SEP_1HR_APP_META.name} · v{SEP_1HR_APP_META.version}</strong>
                <small>
                  <code>{SEP_1HR_APP_META.packageName}</code>
                  {apkInfo.bytes > 0 ? ` · ${formatBytes(apkInfo.bytes)}` : ""}
                </small>
              </div>
            </div>

            {apkInfo.checked && !apkInfo.available ? (
              <span className="sep1hr-apk-missing">
                Build APK pending — check <code>{SEP_1HR_APP_META.localPath}</code>
              </span>
            ) : (
              <a
                href={SEP_1HR_APK_URL}
                download={SEP_1HR_APP_META.fileName}
                className="button button-primary sep1hr-download-btn"
              >
                <Download size={16} />
                <span>Download APK</span>
              </a>
            )}
          </div>

          <div className="sep1hr-local-path">
            <FolderOpen size={15} />
            <span>
              Local repo copy: <code>{SEP_1HR_APP_META.localPath}</code> (also bundled at{" "}
              <code>public{SEP_1HR_APK_URL}</code>)
            </span>
          </div>

          <ol className="sep1hr-steps">
            <li>
              <strong>Download &amp; install</strong> <code>{SEP_1HR_APP_META.fileName}</code> on
              your Android phone (allow Unknown Apps if Android prompts).
            </li>
            <li>
              Click <strong>Create new hash value</strong> on this page so your QR code appears.
            </li>
            <li>
              Open <strong>Seen 1hr</strong> on mobile → tap <strong>Scan QR</strong> → point camera
              at the QR (or paste the pairing code) to log in &amp; sync instantly.
            </li>
          </ol>

          <div className="sep1hr-firebase-note">
            <Info size={16} />
            <div>
              <strong>Built-in GitHub OTA Updates &amp; Firebase Sync</strong>
              <p>
                Seen 1hr checks <code>kumardevanshu7/SeenTasks</code> for newer{" "}
                <code>public/apk/version.json</code> releases automatically — when you push an
                updated APK to GitHub, mobile prompts to download, install, and restart in-app. No
                separate Firebase Console Android registration is needed for QR login or live timer
                sync (<code>settings/liveTimer1hr</code>).
              </p>
            </div>
          </div>
        </article>
      </div>

      {/* Synced 1 Hr Work Snapshot */}
      <article className="sep1hr-card sep1hr-sync-card">
        <div className="sep1hr-sync-head">
          <div className="sep1hr-sync-title">
            <Timer size={18} />
            <div>
              <h2>Live &ldquo;1 Hr Work&rdquo; Sync Preview</h2>
              <p>
                What your phone sees for <strong>{today}</strong> · {oneHourProgress.done}/
                {oneHourProgress.total} completed today ({oneHourProgress.pct}%)
                {focusTimer?.running || focusTimer?.active ? (
                  <>
                    {" · "}
                    <strong>
                      Timer {focusTimer.running ? "Running" : "Paused"}:{" "}
                      {String(Math.floor((focusTimer.secondsLeft || 0) / 60)).padStart(2, "0")}:
                      {String((focusTimer.secondsLeft || 0) % 60).padStart(2, "0")}
                    </strong>
                    {focusTimer.taskTitle ? ` (${focusTimer.taskTitle})` : ""}
                  </>
                ) : null}
              </p>
            </div>
          </div>
          <Link to="/app/1hr" className="button button-secondary sep1hr-open-1hr">
            <span>Open 1 Hour Task</span>
            <ArrowRight size={15} />
          </Link>
        </div>

        <div className="sep1hr-sync-columns">
          <div className="sep1hr-sync-col">
            <h3>Today&apos;s 1-Hour Queue ({oneHourSteps.length})</h3>
            {oneHourSteps.length === 0 ? (
              <p className="sep1hr-empty">
                No tasks queued for today yet. Add one from 1 Hour Task on desktop or directly inside{" "}
                <strong>Seen 1hr</strong> on mobile.
              </p>
            ) : (
              <ul className="sep1hr-task-list">
                {oneHourSteps.slice(0, 8).map((step) => {
                  const pausedEntry = pausedTaskTimers?.[step.id];
                  const shiftedBadge = formatCarriedFromLabel(step, today, pausedEntry);
                  const isLiveStep = focusTimer?.taskId === step.id;
                  const pausedSec = isLiveStep && !focusTimer?.running && focusTimer?.secondsLeft > 0
                    ? focusTimer.secondsLeft
                    : Number(pausedEntry?.secondsLeft) > 0
                      ? Number(pausedEntry.secondsLeft)
                      : 0;
                  const pausedStr = pausedSec > 0
                    ? `${String(Math.floor(pausedSec / 60)).padStart(2, "0")}:${String(pausedSec % 60).padStart(2, "0")}`
                    : "";
                  return (
                    <li key={step.id} className={step.done ? "is-done" : ""}>
                      <span className="sep1hr-task-dot" aria-hidden="true" />
                      <span className="sep1hr-task-title">{step.title}</span>
                      {shiftedBadge ? (
                        <span className="sep1hr-shifted-badge">{shiftedBadge}</span>
                      ) : null}
                      <em>
                        {step.done
                          ? "Done"
                          : isLiveStep && focusTimer?.running
                            ? "Running"
                            : pausedStr
                              ? `Paused · ${pausedStr}`
                              : "Open"}
                      </em>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>

          <div className="sep1hr-sync-col">
            <h3>Recent 1-Hr Focus Sessions ({recentOneHourSessions.length})</h3>
            {recentOneHourSessions.length === 0 ? (
              <p className="sep1hr-empty">
                Finished 60-minute sessions logged on mobile or desktop will appear here automatically.
              </p>
            ) : (
              <ul className="sep1hr-session-list">
                {recentOneHourSessions.map((sess) => (
                  <li key={sess.id}>
                    <strong>{sess.taskTitle || "1 Hr Deep Work"}</strong>
                    <span>
                      {sess.totalMinutes || sess.durationMinutes || 60} min · {sess.dateKey || today}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </article>
    </section>
  );
}
