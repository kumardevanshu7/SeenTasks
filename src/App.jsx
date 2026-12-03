import { lazy, Suspense, useEffect } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import AppLayout from "./components/AppLayout";
import LegalLayout from "./components/LegalLayout";
import ProtectedRoute from "./components/ProtectedRoute";
import ErrorBoundary from "./components/ErrorBoundary";
import { useLenis } from "./lib/useLenis";
import { prefetchCoreApp } from "./lib/prefetchRoute";

// Core screens — eager so home / workspace / flows open instantly
import QuickTasksPage from "./pages/QuickTasksPage";
import WorkspacePage from "./pages/WorkspacePage";
import FlowsPage from "./pages/FlowsPage";
import FlowPage from "./pages/FlowPage";
import ReportPage from "./pages/ReportPage";
import FlowReportPage from "./pages/FlowReportPage";
import AchievementsPage from "./pages/AchievementsPage";
import AnalyticsPage from "./pages/AnalyticsPage";
import OneHourPage from "./pages/OneHourPage";
import TaskDetailPage from "./pages/TaskDetailPage";

const LandingPage = lazy(() => import("./pages/LandingPage"));
const TodayPage = lazy(() => import("./pages/TodayPage"));
const CalendarPage = lazy(() => import("./pages/CalendarPage"));
const PersonaPage = lazy(() => import("./pages/PersonaPage"));
const BinPage = lazy(() => import("./pages/BinPage"));
const TeamPage = lazy(() => import("./pages/TeamPage"));
const SettingsPage = lazy(() => import("./pages/SettingsPage"));
const ExplorePage = lazy(() => import("./pages/ExplorePage"));
const Sep1HrPage = lazy(() => import("./pages/Sep1HrPage"));
const MobileAuthPage = lazy(() => import("./pages/MobileAuthPage"));
const AboutPage = lazy(() => import("./pages/AboutPage"));
const PrivacyPage = lazy(() => import("./pages/PrivacyPage"));
const TermsPage = lazy(() => import("./pages/TermsPage"));
const DisclaimerPage = lazy(() => import("./pages/DisclaimerPage"));
const ContactPage = lazy(() => import("./pages/ContactPage"));
const GuidePage = lazy(() => import("./pages/GuidePage"));

function RouteFallback() {
  return (
    <div className="auth-loading" aria-label="Loading page">
      <span className="auth-loading-mark" aria-hidden="true">✦</span>
    </div>
  );
}

export default function App() {
  useLenis();

  useEffect(() => {
    prefetchCoreApp();
  }, []);

  return (
    <ErrorBoundary>
      <Suspense fallback={<RouteFallback />}>
        <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/mobile-auth" element={<MobileAuthPage />} />

        <Route element={<LegalLayout />}>
          <Route path="guide" element={<GuidePage />} />
          <Route path="about" element={<AboutPage />} />
          <Route path="privacy" element={<PrivacyPage />} />
          <Route path="terms" element={<TermsPage />} />
          <Route path="disclaimer" element={<DisclaimerPage />} />
          <Route path="contact" element={<ContactPage />} />
        </Route>

        <Route element={<ProtectedRoute />}>
          <Route path="/app" element={<AppLayout />}>
            <Route index element={<QuickTasksPage />} />
            <Route path="quick" element={<Navigate to="/app" replace />} />
            <Route path="today" element={<TodayPage />} />
            <Route path="calendar" element={<CalendarPage />} />
            <Route path="guide" element={<GuidePage inApp />} />
            <Route path="persona" element={<PersonaPage />} />
            <Route path="assistant" element={<Navigate to="/app" replace />} />
            <Route path="bin" element={<BinPage />} />
            <Route path="team" element={<TeamPage />} />
            <Route path="settings" element={<SettingsPage />} />
            <Route path="explore" element={<ExplorePage />} />
            <Route path="workspace/:workspaceId" element={<WorkspacePage />} />
            <Route path="task/:taskId" element={<TaskDetailPage />} />
            <Route path="tasks/:taskId" element={<Navigate to="/app/task/:taskId" replace />} />
            <Route path="1hr" element={<OneHourPage />} />
            <Route path="1-hour" element={<Navigate to="/app/1hr" replace />} />
            <Route path="one-hour" element={<Navigate to="/app/1hr" replace />} />
            <Route path="sep-1hr" element={<Sep1HrPage />} />
            <Route path="sep1hr" element={<Navigate to="/app/sep-1hr" replace />} />
            <Route path="flows" element={<FlowsPage />} />
            <Route path="flows/:flowId" element={<FlowPage />} />
            <Route path="reports" element={<ReportPage />} />
            <Route path="reports/:flowId" element={<FlowReportPage />} />
            <Route path="achievements" element={<AchievementsPage />} />
            <Route path="analytics" element={<AnalyticsPage />} />
            <Route path="about" element={<Navigate to="/about" replace />} />
            <Route path="privacy" element={<Navigate to="/privacy" replace />} />
            <Route path="terms" element={<Navigate to="/terms" replace />} />
            <Route path="disclaimer" element={<Navigate to="/disclaimer" replace />} />
            <Route path="contact" element={<Navigate to="/contact" replace />} />
          </Route>
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  </ErrorBoundary>
  );
}
