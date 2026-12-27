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
          </Route>
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
      </AuthProvider>
  );
}

export default App;
