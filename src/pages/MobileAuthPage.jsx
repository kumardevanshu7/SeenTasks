import { useEffect, useState } from "react";
import { getRedirectResult, signInWithPopup, signInWithRedirect } from "firebase/auth";
import Logo from "../components/Logo";
import { auth, authPersistenceReady, googleProvider } from "../lib/firebase";
import { useAuth } from "../hooks/useAuth";

function GoogleIcon() {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" width="18" height="18">
      <path fill="#4285F4" d="M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.9h5.4a4.6 4.6 0 0 1-2 3v2.6h3.3c1.9-1.8 2.9-4.4 2.9-7.5Z" />
      <path fill="#34A853" d="M12 22c2.7 0 5-.9 6.7-2.3l-3.3-2.6c-.9.6-2 1-3.4 1a5.9 5.9 0 0 1-5.5-4.1H3.1v2.7A10 10 0 0 0 12 22Z" />
      <path fill="#FBBC05" d="M6.5 14a6 6 0 0 1 0-3.8V7.5H3.1a10 10 0 0 0 0 9.2L6.5 14Z" />
      <path fill="#EA4335" d="M12 6.1c1.6 0 3 .5 4.1 1.6l3.1-3A10 10 0 0 0 3.1 7.5l3.4 2.7A5.9 5.9 0 0 1 12 6.1Z" />
    </svg>
  );
}

function buildAppCallbackUrl(user) {
  const params = new URLSearchParams({
    mode: "standalone",
    name: user?.displayName || "",
    email: user?.email || "",
    uid: user?.uid || "",
  });
  return `seen1hr://auth?${params.toString()}`;
}

export default function MobileAuthPage() {
  const { user, loading } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [callbackUrl, setCallbackUrl] = useState("");

  useEffect(() => {
    let mounted = true;
    (async () => {
      try {
        await authPersistenceReady;
        const result = await getRedirectResult(auth);
        if (mounted && result?.user) {
          const url = buildAppCallbackUrl(result.user);
          setCallbackUrl(url);
          window.location.href = url;
        }
      } catch (err) {
        if (mounted) {
          setError(err?.message || "Could not complete Google Sign-In.");
        }
      }
    })();
    return () => {
      mounted = false;
    };
  }, []);

  const launchReturnToApp = (targetUser) => {
    const url = buildAppCallbackUrl(targetUser);
    setCallbackUrl(url);
    window.location.href = url;
  };

  const handleGoogleSignIn = async () => {
    setBusy(true);
    setError("");
    try {
      await authPersistenceReady;
      const result = await signInWithPopup(auth, googleProvider);
      if (result?.user) {
        launchReturnToApp(result.user);
      }
    } catch (err) {
      const code = err?.code || "";
      if (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment") {
        try {
          await signInWithRedirect(auth, googleProvider);
          return;
        } catch (redirErr) {
          setError(redirErr?.message || "Google Sign-In failed.");
        }
      } else if (code !== "auth/popup-closed-by-user" && code !== "auth/cancelled-popup-request") {
        setError(err?.message || "Google Sign-In failed.");
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <main
      style={{
        minHeight: "100dvh",
        background: "#FAF9F5",
        color: "#141413",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        padding: "24px 16px",
        fontFamily: "Inter, system-ui, sans-serif",
      }}
    >
      <section
        style={{
          width: "100%",
          maxWidth: "400px",
          background: "#FFFFFF",
          border: "1px solid #E6DFD8",
          borderRadius: "20px",
          padding: "24px",
          boxShadow: "0 14px 36px rgba(20, 20, 19, 0.06)",
          display: "flex",
          flexDirection: "column",
          gap: "14px",
        }}
      >
        <div style={{ display: "flex", alignItems: "center", gap: "10px" }}>
          <Logo size={28} />
          <div>
            <p style={{ margin: 0, fontSize: "10px", letterSpacing: "0.08em", color: "#6C6A64", fontWeight: 700 }}>
              SEEN 1HR · STANDALONE APP MODE
            </p>
            <h1 style={{ margin: "2px 0 0", fontSize: "19px", fontWeight: 700 }}>
              Sign in with Google
            </h1>
          </div>
        </div>

        <p style={{ margin: 0, fontSize: "13px", lineHeight: 1.5, color: "#3D3D3A" }}>
          Choose your Google account to label your local <strong>Seen 1hr</strong> profile. Your tasks,
          timer &amp; logs will stay strictly on your phone (no Desktop sync in App Mode).
        </p>

        {error && (
          <div
            role="alert"
            style={{
              background: "#FDF2F2",
              border: "1px solid #F5C2C2",
              color: "#B42318",
              borderRadius: "12px",
              padding: "10px 12px",
              fontSize: "12px",
            }}
          >
            {error}
          </div>
        )}

        {callbackUrl ? (
          <a
            href={callbackUrl}
            className="button button-primary"
            style={{ justifyContent: "center", textDecoration: "none", padding: "12px 16px", borderRadius: "14px" }}
          >
            Return to Seen 1hr
          </a>
        ) : null}

        {!loading && user ? (
          <button
            type="button"
            className="button button-primary"
            disabled={busy}
            onClick={() => launchReturnToApp(user)}
            style={{ justifyContent: "center", padding: "12px 16px", borderRadius: "14px" }}
          >
            Continue as {user.displayName || user.email}
          </button>
        ) : null}

        <button
          type="button"
          className="button button-secondary"
          disabled={busy}
          onClick={handleGoogleSignIn}
          style={{
            justifyContent: "center",
            gap: "10px",
            padding: "12px 16px",
            borderRadius: "14px",
            background: "#F5F0E8",
            border: "1px solid #E6DFD8",
            color: "#141413",
            fontWeight: 600,
          }}
        >
          <GoogleIcon />
          <span>{busy ? "Signing in…" : user ? "Choose another Google account" : "Sign in with Google"}</span>
        </button>
      </section>
    </main>
  );
}
