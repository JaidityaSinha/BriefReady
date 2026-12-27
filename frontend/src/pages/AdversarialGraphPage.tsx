import { useEffect, useMemo, useState } from "react";
import { Background, Controls, ReactFlow, type Edge, type Node, type NodeProps, type NodeTypes } from "@xyflow/react";
import { AlertCircle, Network, ShieldAlert } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { getAdversarialGraph, getAdversarialRuns, getApiErrorMessage, getProjects } from "../services/projectApi";
import type { AdversarialGraph, AdversarialRun, ProjectSummary } from "../types/api";
import "@xyflow/react/dist/style.css";
import "./AdversarialGraphPage.css";

type FlowData = Record<string, unknown> & { label: string; type: string; severity?: string };
type FlowNode = Node<FlowData>;
const value = (data: Record<string, unknown>, key: string) => data[key] == null ? "" : String(data[key]);

function AdversarialNode({ data }: NodeProps<FlowNode>) {
    return <div className="adversarial-flow-card">
        <div><span>{data.type}</span>{data.severity && <strong className={`adversarial-flow-severity adversarial-flow-severity--${data.severity.toLowerCase()}`}>{data.severity}</strong>}</div>
        <strong className="adversarial-flow-card__label">{data.label}</strong>
    </div>;
}
const nodeTypes: NodeTypes = { default: AdversarialNode };

function AdversarialGraphPage() {
    const [params, setParams] = useSearchParams();
    const projectId = params.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [runs, setRuns] = useState<AdversarialRun[]>([]);
    const [runId, setRunId] = useState("");
    const [graph, setGraph] = useState<AdversarialGraph | null>(null);
    const [analyst, setAnalyst] = useState("ALL");
    const [severity, setSeverity] = useState("ALL");
    const [review, setReview] = useState("ALL");
    const [selectedId, setSelectedId] = useState<string | null>(null);
    const [error, setError] = useState("");
    const activeRun = runs.find((item) => item.id === runId) ?? null;

    useEffect(() => {
        getProjects().then((items) => {
            setProjects(items);
            if (!projectId && items[0]) setParams({ projectId: items[0].id }, { replace: true });
        }).catch((reason: unknown) => setError(getApiErrorMessage(reason)));
    }, [projectId, setParams]);

    useEffect(() => {
        if (!projectId) { setRuns([]); setGraph(null); return; }
        let alive = true;
        const load = () => getAdversarialRuns(projectId).then((items) => {
            if (!alive) return;
            setRuns(items);
            setRunId((current) => current && items.some((item) => item.id === current) ? current : items[0]?.id ?? "");
        }).catch((reason: unknown) => { if (alive) setError(getApiErrorMessage(reason)); });
        void load();
        const interval = window.setInterval(() => { void load(); }, 3500);
        return () => { alive = false; window.clearInterval(interval); };
    }, [projectId]);

    useEffect(() => {
        if (!projectId || !runId) { setGraph(null); return; }
        let alive = true;
        getAdversarialGraph(projectId, runId).then((result) => { if (alive) setGraph(result); })
            .catch((reason: unknown) => { if (alive) setError(getApiErrorMessage(reason)); });
        return () => { alive = false; };
    }, [projectId, runId, activeRun]);
    const visible = useMemo(() => {
        const findings = new Set((activeRun?.findings ?? []).filter((item) =>
            (analyst === "ALL" || item.analysts.includes(analyst) || item.analyst === analyst)
            && (severity === "ALL" || item.severity === severity)
            && (review === "ALL" || item.reviewStatus === review),
        ).map((item) => `finding:${item.id}`));
        if (!graph) return { nodes: [] as FlowNode[], edges: [] as Edge[] };
        const allowed = new Set<string>(findings);
        let expanded = true;
        while (expanded) {
            expanded = false;
            graph.edges.forEach((edge) => {
                if (allowed.has(edge.source) && !allowed.has(edge.target)) { allowed.add(edge.target); expanded = true; }
                if (allowed.has(edge.target) && !allowed.has(edge.source)) { allowed.add(edge.source); expanded = true; }
            });
        }
        const connectedToSelection = new Set<string>();
        if (selectedId) {
            connectedToSelection.add(selectedId);
            graph.edges.filter((edge) => edge.source === selectedId || edge.target === selectedId)
                .forEach((edge) => { connectedToSelection.add(edge.source); connectedToSelection.add(edge.target); });
        }
        const nodes = graph.nodes.filter((node) => allowed.has(node.id)).map((node, index) => ({
            id: node.id,
            type: "default",
            position: { x: (index % 4) * 265, y: Math.floor(index / 4) * 190 },
            data: { ...node.data, label: node.label, type: node.type, severity: value(node.data, "severity") },
            className: `adversarial-flow__node adversarial-flow__node--${node.type.toLowerCase()}${value(node.data, "severity") ? ` adversarial-flow__node--${value(node.data, "severity").toLowerCase()}` : ""}${selectedId === node.id ? " adversarial-flow__node--selected" : selectedId && !connectedToSelection.has(node.id) ? " adversarial-flow__node--dimmed" : ""}`,
        }));
        const edges = graph.edges.filter((edge) => allowed.has(edge.source) && allowed.has(edge.target)).map((edge) => ({
            id: edge.id, source: edge.source, target: edge.target, label: edge.relationshipType.replaceAll("_", " "),
            animated: false, style: { stroke: selectedId && (edge.source === selectedId || edge.target === selectedId) ? "var(--color-primary)" : "var(--color-border-strong, #aab1b9)", strokeWidth: selectedId && (edge.source === selectedId || edge.target === selectedId) ? 2.5 : 1.2, opacity: selectedId && edge.source !== selectedId && edge.target !== selectedId ? 0.28 : 1 },
        }));
        return { nodes, edges };
    }, [graph, activeRun, analyst, severity, review, selectedId]);

    const selected = visible.nodes.find((node) => node.id === selectedId) ?? null;
    const selectedData = selected?.data as Record<string, unknown> | undefined;
    const selectedEvidence = selected?.data.type === "EVIDENCE";

    return <main className="adversarial-graph-page">
        <header className="adversarial-graph-header">
            <div><h1>Adversarial graph</h1><p>Explore findings, affected requirements, source evidence, and mitigations from one immutable analysis run.</p></div>
            <label>Project<select value={projectId} onChange={(event) => setParams({ projectId: event.target.value })}>
                <option value="">Select a project</option>{projects.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
            </select></label>
        </header>
        {error && <div className="adversarial-graph-error" role="alert"><AlertCircle size={17}/>{error}</div>}
        {!projectId || runs.length === 0 ? <section className="adversarial-graph-empty"><ShieldAlert size={26}/><h2>No adversarial runs yet</h2><p>Start an analysis from the Adversarial Testing workspace to populate this graph.</p></section> : <>
            <section className="adversarial-graph-toolbar" aria-label="Graph filters">
                <label>Run<select value={runId} onChange={(event) => { setRunId(event.target.value); setSelectedId(null); }}>
                    {runs.map((item) => <option key={item.id} value={item.id}>{new Date(item.createdAt).toLocaleString()} · {item.status}</option>)}
                </select></label>
                <label>Analyst<select value={analyst} onChange={(event) => setAnalyst(event.target.value)}><option value="ALL">All analysts</option>{["EDGE_CASE","SECURITY","FAILURE","FEASIBILITY"].map((item)=><option key={item}>{item}</option>)}</select></label>
                <label>Severity<select value={severity} onChange={(event) => setSeverity(event.target.value)}><option value="ALL">All severity levels</option>{["HIGH","MEDIUM","LOW"].map((item)=><option key={item}>{item}</option>)}</select></label>
                <label>Review status<select value={review} onChange={(event) => setReview(event.target.value)}><option value="ALL">All review states</option>{["PENDING","ACCEPTED","REJECTED","ADDRESSED"].map((item)=><option key={item}>{item}</option>)}</select></label>
                <span className={`adversarial-run-state adversarial-run-state--${activeRun?.status.toLowerCase()}`}>{activeRun?.status.replaceAll("_", " ")}</span>
            </section>
            <section className="adversarial-graph-workspace">
                <div className="adversarial-graph-canvas" aria-label="Adversarial findings graph">
                    {visible.nodes.length ? <ReactFlow nodes={visible.nodes} edges={visible.edges} nodeTypes={nodeTypes} fitView minZoom={0.18} maxZoom={1.6} nodesConnectable={false} onNodeClick={(_, node) => setSelectedId(node.id)} onPaneClick={() => setSelectedId(null)}>
                        <Background color="var(--color-border)" gap={24} size={1}/><Controls position="bottom-left"/>
                    </ReactFlow> : <p className="adversarial-graph-empty-hint">No findings match these filters.</p>}
                </div>
                <aside className="adversarial-graph-inspector" aria-label="Finding evidence and reasoning">
                    {selected ? <><span className="adversarial-inspector-kicker">{selected.data.type}</span><h2>{selected.data.label}</h2>
                        {selectedData?.severity && <p className={`adversarial-severity adversarial-severity--${String(selectedData.severity).toLowerCase()}`}>{String(selectedData.severity)} severity · {value(selectedData,"priority")} priority</p>}
                        {selectedData?.reasoning && <section><h3>AI reasoning</h3><p>{value(selectedData,"reasoning")}</p></section>}
                        {selectedEvidence && <section><h3>Source evidence</h3><blockquote>{value(selectedData ?? {},"excerpt")}</blockquote><small>Quoted project context</small></section>}
                        {selectedData?.riskBasis && <section><h3>Risk basis</h3><p>{value(selectedData,"riskBasis")}</p></section>}
                        {selectedData?.confidence !== undefined && <section><h3>Confidence</h3><p>{value(selectedData,"confidence")} · support strength, not probability</p></section>}
                        {selectedData?.resolution && <section><h3>Human resolution</h3><p>{value(selectedData,"resolution")}</p></section>}
                        {selectedData?.originalOutputs && <section><h3>Analyst attribution</h3><p>{(selectedData.originalOutputs as string[]).length} original analyst output(s) preserved.</p></section>}
                        {selectedData?.requirementId && <section><Link className="adversarial-provenance-link" to={`/graph?projectId=${projectId}&requirementId=${value(selectedData,"requirementId")}`}>Open requirement in Provenance Graph</Link></section>}
                    </> : <div className="adversarial-graph-inspector-empty"><Network size={22}/><p>Select a graph node to inspect its context.</p></div>}
                </aside>
            </section>
        </>}
    </main>;
}

export default AdversarialGraphPage;
