import { lazy, Suspense } from "react";
import {
  BrowserRouter,
  Routes,
  Route,
  Navigate,
} from "react-router-dom";

import AppLayout from "./components/layout/AppLayout";
import OverviewPage from "./pages/OverviewPage";

const ProvenanceGraphPage = lazy(() => import("./pages/ProvenanceGraphPage"));
const ScopeDriftPage = lazy(() => import("./pages/ScopeDriftPage"));
const ProjectBriefPage = lazy(() => import("./pages/ProjectBriefPage"));
const BriefHistoryPage = lazy(() => import("./pages/BriefHistoryPage"));

function App() {
  return (
      <BrowserRouter>
        <Routes>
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
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
  );
}

export default App;
