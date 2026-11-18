import { Component } from "react";
import { RotateCcw } from "lucide-react";

export default class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  componentDidCatch(error, errorInfo) {
    console.error("SeenTasks uncaught error:", error, errorInfo);
  }

  handleReload = () => {
    window.location.reload();
  };

  handleResetAndReload = () => {
    try {
      localStorage.removeItem("seentasks-profile-cache");
    } catch {
      // ignore
    }
    window.location.href = "/";
  };

  render() {
    if (this.state.hasError) {
      return (
        <div
          className="error-boundary-screen"
          style={{
            minHeight: "100vh",
            display: "grid",
            placeItems: "center",
            padding: "24px",
            background: "var(--canvas, #faf9f5)",
            color: "var(--ink, #1e293b)",
            fontFamily: "var(--font-sans, system-ui, sans-serif)",
            textAlign: "center",
          }}
        >
          <div
            style={{
              maxWidth: "440px",
              display: "flex",
              flexDirection: "column",
              alignItems: "center",
              gap: "14px",
              background: "#ffffff",
              padding: "32px 28px",
              borderRadius: "20px",
              border: "1px solid rgba(0, 0, 0, 0.08)",
              boxShadow: "0 12px 32px rgba(0, 0, 0, 0.06)",
            }}
          >
            <span
              style={{
                fontSize: "32px",
                color: "var(--primary, #d97706)",
                lineHeight: 1,
              }}
            >
              ✦
            </span>
            <h2
              style={{
                margin: 0,
                fontSize: "20px",
                fontWeight: 700,
                color: "var(--ink, #1e293b)",
              }}
            >
              Something interrupted your day
            </h2>
            <p
              style={{
                margin: 0,
                fontSize: "13.5px",
                color: "var(--muted, #64748b)",
                lineHeight: 1.5,
              }}
            >
              The app encountered an unexpected issue while loading. A quick reload usually clears it up.
            </p>
            <div style={{ display: "flex", gap: "10px", marginTop: "10px", flexWrap: "wrap", justifyContent: "center" }}>
              <button
                type="button"
                className="button button-primary"
                onClick={this.handleReload}
                style={{ display: "inline-flex", alignItems: "center", gap: "6px" }}
              >
                <RotateCcw size={14} />
                <span>Reload app</span>
              </button>
              <button
                type="button"
                className="button button-secondary"
                onClick={this.handleResetAndReload}
              >
                Go to home
              </button>
            </div>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
