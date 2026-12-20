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

function PlaceholderPage({ title }: { title: string }) {
  return (
      <div>
        <h1>{title}</h1>
        <p>This workspace module is under development.</p>
      </div>
  );
}

function App() {
  return (
      <BrowserRouter>
        <Routes>
          <Route element={<AppLayout />}>
            <Route path="/" element={<OverviewPage />} />
            <Route
                path="/brief"
                element={<PlaceholderPage title="Project Brief" />}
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
            <Route
                path="/settings"
                element={<PlaceholderPage title="Settings" />}
            />
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
  );
}

export default App;
