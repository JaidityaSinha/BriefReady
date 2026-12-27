import { lazy, Suspense } from "react";
import {
  BrowserRouter,
  Routes,
  Route,
  Navigate,
} from "react-router-dom";

import AppLayout from "./components/layout/AppLayout";
import OverviewPage from "./pages/OverviewPage";
import AuthPage from "./pages/AuthPage";
import { AuthProvider } from "./contexts/AuthContext";
import { useAuth } from "./contexts/useAuth";
import { Outlet, useLocation } from "react-router-dom";

const ProvenanceGraphPage = lazy(() => import("./pages/ProvenanceGraphPage"));
const ScopeDriftPage = lazy(() => import("./pages/ScopeDriftPage"));
const ProjectBriefPage = lazy(() => import("./pages/ProjectBriefPage"));
const BriefHistoryPage = lazy(() => import("./pages/BriefHistoryPage"));
const AdversarialGraphPage = lazy(() => import("./pages/AdversarialGraphPage"));
const AdversarialTestingPage = lazy(() => import("./pages/AdversarialTestingPage"));
const TeamAccessPage = lazy(() => import("./pages/TeamAccessPage"));
const TeamAcceptancePage = lazy(() => import("./pages/TeamAcceptancePage"));

function RequireAuth() {
  const { user, loading } = useAuth();
  const location = useLocation();
  if (loading) return <p role="status">Checking your session…</p>;
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  return <Outlet />;
}

function App() {
  return (
      <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<AuthPage />} />
          <Route element={<RequireAuth />}>
          <Route element={<AppLayout />}>
            <Route path="/" element={<OverviewPage />} />
            <Route
                path="/brief"
                element={
                    <Suspense fallback={<p role="status">Loading project brief…</p>}>
                        <ProjectBriefPage />
                    </Suspense>
                }
            />
            <Route
                path="/history"
                element={
                    <Suspense fallback={<p role="status">Loading brief history…</p>}>
                        <BriefHistoryPage />
                    </Suspense>
                }
            />
            <Route
                path="/graph"
                element={
                    <Suspense fallback={<p role="status">Loading graph…</p>}>
                        <ProvenanceGraphPage />
                    </Suspense>
                }
            />
            <Route
                path="/scope-drift"
                element={
                    <Suspense fallback={<p role="status">Loading scope review…</p>}>
                        <ScopeDriftPage />
                    </Suspense>
                }
            />
            <Route path="/adversarial-graph" element={
                <Suspense fallback={<p role="status">Loading adversarial graph…</p>}>
                    <AdversarialGraphPage />
                </Suspense>
            } />
            <Route path="/adversarial-testing" element={<Suspense fallback={<p role="status">Loading adversarial workspace…</p>}><AdversarialTestingPage /></Suspense>} />
            <Route path="/team" element={<Suspense fallback={<p role="status">Loading team access…</p>}><TeamAccessPage /></Suspense>} />
            <Route path="/invite" element={<Suspense fallback={<p role="status">Checking invitation…</p>}><TeamAcceptancePage kind="invite" /></Suspense>} />
            <Route path="/ownership" element={<Suspense fallback={<p role="status">Checking transfer…</p>}><TeamAcceptancePage kind="ownership" /></Suspense>} />
          </Route>
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
      </AuthProvider>
  );
}

export default App;
