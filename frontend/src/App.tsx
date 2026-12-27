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
import PageLoadingSkeleton from "./components/ui/PageLoadingSkeleton";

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
  if (loading) return <PageLoadingSkeleton label="Checking your session" fullScreen />;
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
                    <Suspense fallback={<PageLoadingSkeleton label="Loading project brief" />}>
                        <ProjectBriefPage />
                    </Suspense>
                }
            />
            <Route
                path="/history"
                element={
                    <Suspense fallback={<PageLoadingSkeleton label="Loading brief history" />}>
                        <BriefHistoryPage />
                    </Suspense>
                }
            />
            <Route
                path="/graph"
                element={
                    <Suspense fallback={<PageLoadingSkeleton label="Loading provenance graph" />}>
                        <ProvenanceGraphPage />
                    </Suspense>
                }
            />
            <Route
                path="/scope-drift"
                element={
                    <Suspense fallback={<PageLoadingSkeleton label="Loading scope review" />}>
                        <ScopeDriftPage />
                    </Suspense>
                }
            />
            <Route path="/adversarial-graph" element={
                <Suspense fallback={<PageLoadingSkeleton label="Loading adversarial graph" />}>
                    <AdversarialGraphPage />
                </Suspense>
            } />
            <Route path="/adversarial-testing" element={<Suspense fallback={<PageLoadingSkeleton label="Loading adversarial workspace" />}><AdversarialTestingPage /></Suspense>} />
            <Route path="/team" element={<Suspense fallback={<PageLoadingSkeleton label="Loading team access" />}><TeamAccessPage /></Suspense>} />
            <Route path="/invite" element={<Suspense fallback={<PageLoadingSkeleton label="Checking invitation" />}><TeamAcceptancePage kind="invite" /></Suspense>} />
            <Route path="/ownership" element={<Suspense fallback={<PageLoadingSkeleton label="Checking transfer" />}><TeamAcceptancePage kind="ownership" /></Suspense>} />
          </Route>
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
      </AuthProvider>
  );
}

export default App;
