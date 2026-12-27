import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
    Background,
    Controls,
    Handle,
    MarkerType,
    Position,
    ReactFlow,
    useNodesState,
    type Edge,
    type Node,
    type NodeProps,
    type NodeTypes,
    type OnNodesChange,
    type ReactFlowInstance,
} from "@xyflow/react";
import { AlertCircle, Network, ShieldAlert } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { useNodeDragPhysics } from "../hooks/useNodeDragPhysics";
import Skeleton from "../components/ui/Skeleton";
import { getAdversarialGraph, getAdversarialRuns, getApiErrorMessage, getProjects } from "../services/projectApi";
import type { AdversarialGraph, AdversarialGraphNode, AdversarialRun, ProjectSummary } from "../types/api";
import "@xyflow/react/dist/style.css";
import "./AdversarialGraphPage.css";

type FlowData = Record<string, unknown> & { label: string; nodeType: string };
type FlowNode = Node<FlowData>;
type Point = { x: number; y: number };

function value(data: Record<string, unknown>, key: string): string {
    const item = data[key];
    return item == null ? "" : String(item);
}

function displayTime(raw: string): string {
    const parsed = new Date(raw);
    return Number.isNaN(parsed.getTime()) ? raw : parsed.toLocaleString();
}

function AdversarialNode({ data }: NodeProps<FlowNode>) {
    const status = value(data, "reviewStatus") || value(data, "status");
    const severity = value(data, "severity");
    const excerpt = value(data, "text") || value(data, "excerpt") || value(data, "failureMessage");
    return <div className={`adversarial-node adversarial-node--${data.nodeType.toLowerCase()}${status ? ` adversarial-node--${status.toLowerCase()}` : ""}${severity ? ` adversarial-node--${severity.toLowerCase()}` : ""}`}>
        <Handle type="target" position={Position.Top} id="target-top" />
        <Handle type="target" position={Position.Right} id="target-right" />
        <Handle type="target" position={Position.Bottom} id="target-bottom" />
        <Handle type="target" position={Position.Left} id="target-left" />
        <div className="adversarial-node__heading"><span>{data.nodeType.replaceAll("_", " ")}</span>
            {(status || severity) && <strong className="adversarial-node__badge">{status || severity}</strong>}
        </div>
        <strong className="adversarial-node__label">{data.label}</strong>
        {excerpt && <span className="adversarial-node__excerpt">{excerpt}</span>}
        <Handle type="source" position={Position.Top} id="source-top" />
        <Handle type="source" position={Position.Right} id="source-right" />
        <Handle type="source" position={Position.Bottom} id="source-bottom" />
        <Handle type="source" position={Position.Left} id="source-left" />
    </div>;
}

const nodeTypes: NodeTypes = { graphNode: AdversarialNode };

const GRAPH_NODE_WIDTH = 210;
const GRAPH_NODE_HEIGHT = 130;
const GRAPH_NODE_SPACING = 248;

function getHandlePair(source: Point, target: Point) {
    const deltaX = target.x - source.x;
    const deltaY = target.y - source.y;
    if (Math.abs(deltaX) > Math.abs(deltaY)) {
        return deltaX > 0
            ? { source: "source-right", target: "target-left" }
            : { source: "source-left", target: "target-right" };
    }
    return deltaY > 0
        ? { source: "source-bottom", target: "target-top" }
        : { source: "source-top", target: "target-bottom" };
}

function makeLayoutNodes(graph: AdversarialGraph): FlowNode[] {
    const run = graph.nodes.find((node) => node.type === "RUN");
    if (!run) return [];

    const findings = graph.nodes.filter((node) => node.type === "FINDING");
    const responses = graph.nodes.filter((node) => node.type === "HUMAN_RESPONSE");
    const responseEdges = graph.edges.filter((edge) => edge.relationshipType === "RESPONDED_TO");
    const responseIdsByFinding = new Map<string, string[]>();
    responseEdges.forEach((edge) => {
        responseIdsByFinding.set(edge.target, [
            ...(responseIdsByFinding.get(edge.target) ?? []), edge.source,
        ]);
    });
    const positions = new Map<string, Point>();
    const angles = new Map<string, number>();
    positions.set(run.id, { x: -GRAPH_NODE_WIDTH / 2, y: -GRAPH_NODE_HEIGHT / 2 });
    const findingRadius = Math.max(370, findings.length * GRAPH_NODE_SPACING / (2 * Math.PI));
    const firstRingAngle = -Math.PI / 2;

    findings.forEach((node, index) => {
        const angle = firstRingAngle + index * 2 * Math.PI / Math.max(findings.length, 1);
        angles.set(node.id, angle);
        positions.set(node.id, {
            x: Math.cos(angle) * findingRadius - GRAPH_NODE_WIDTH / 2,
            y: Math.sin(angle) * findingRadius - GRAPH_NODE_HEIGHT / 2,
        });
    });

    const findingById = new Map(findings.map((node) => [node.id, node]));
    responses.forEach((response) => {
        const findingId = responseEdges.find((edge) => edge.source === response.id)?.target;
        const angle = findingId ? angles.get(findingId) : undefined;
        if (angle == null) return;
        const siblings = (responseIdsByFinding.get(findingId!) ?? [])
            .map((id) => responses.find((item) => item.id === id))
            .filter((item): item is AdversarialGraphNode => item != null)
            .sort((left, right) => value(left.data, "authoredAt").localeCompare(value(right.data, "authoredAt"))
                || left.id.localeCompare(right.id));
        const siblingIndex = siblings.findIndex((item) => item.id === response.id);
        const radius = findingRadius + 280 + Math.max(0, Math.floor(siblings.length / 7)) * GRAPH_NODE_SPACING;
        const angularSpacing = Math.min(0.52, GRAPH_NODE_SPACING / radius);
        const responseAngle = angle + (siblingIndex - (siblings.length - 1) / 2) * angularSpacing;
        positions.set(response.id, {
            x: Math.cos(responseAngle) * radius - GRAPH_NODE_WIDTH / 2,
            y: Math.sin(responseAngle) * radius - GRAPH_NODE_HEIGHT / 2,
        });
    });

    return graph.nodes.filter((node) => node.id === run.id || findingById.has(node.id)
        || (node.type === "HUMAN_RESPONSE" && positions.has(node.id))).map((node) => ({
        id: node.id,
        type: "graphNode",
        position: positions.get(node.id) ?? { x: 0, y: 0 },
        data: { ...node.data, label: node.type === "RUN" ? "Original source" : node.label, nodeType: node.type },
        draggable: true,
        sourcePosition: Position.Bottom,
        targetPosition: Position.Top,
    }));
}

function makeFlowEdges(
    graph: AdversarialGraph,
    positions: Map<string, Point>,
    selectedNodeId: string | null,
    selectedEdgeId: string | null,
): Edge[] {
    const nodeById = new Map(graph.nodes.map((node) => [node.id, node]));
    return graph.edges.map((edge) => {
        const selected = edge.id === selectedEdgeId;
        const adjacent = selectedNodeId === edge.source || selectedNodeId === edge.target;
        const reversedResponse = edge.relationshipType === "RESPONDED_TO";
        const sourceId = reversedResponse ? edge.target : edge.source;
        const targetId = reversedResponse ? edge.source : edge.target;
        const source = positions.get(sourceId) ?? { x: 0, y: 0 };
        const target = positions.get(targetId) ?? { x: 0, y: 0 };
        const handles = getHandlePair(source, target);
        const targetStatus = value(nodeById.get(edge.target)?.data ?? {}, "reviewStatus")
            || value(nodeById.get(edge.target)?.data ?? {}, "status");
        const stroke = targetStatus === "REJECTED" ? "var(--color-danger-text)"
            : targetStatus === "ACCEPTED" || targetStatus === "ADDRESSED" ? "var(--color-success-text)"
                : "var(--adversarial-edge-pending)";
        return {
            id: edge.id,
            source: sourceId,
            target: targetId,
            sourceHandle: handles.source,
            targetHandle: handles.target,
            type: "straight",
            label: edge.relationshipType.toLowerCase().replaceAll("_", " "),
            labelShowBg: true,
            labelBgStyle: { fill: "var(--color-surface)", fillOpacity: 0.98, stroke: "var(--color-border)", strokeWidth: 1 },
            labelBgPadding: [7, 4] as [number, number],
            labelStyle: { fill: "var(--color-text-secondary)", fontSize: 11, fontWeight: 600 },
            markerEnd: { type: MarkerType.ArrowClosed, color: stroke },
            style: {
                stroke,
                strokeWidth: selected || adjacent ? 2.4 : 1.35,
                opacity: selectedNodeId && !adjacent && !selected ? 0.25 : 0.9,
            },
            interactionWidth: 24,
        };
    });
}

function AdversarialGraphPage() {
    const [params, setParams] = useSearchParams();
    const projectId = params.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoaded, setProjectsLoaded] = useState(false);
    const [runs, setRuns] = useState<AdversarialRun[]>([]);
    const [loadedRunsProjectId, setLoadedRunsProjectId] = useState<string | null>(null);
    const [runId, setRunId] = useState("");
    const [graph, setGraph] = useState<AdversarialGraph | null>(null);
    const [loadedGraphKey, setLoadedGraphKey] = useState("");
    const [analyst, setAnalyst] = useState("ALL");
    const [severity, setSeverity] = useState("ALL");
    const [review, setReview] = useState("ALL");
    const [selectedId, setSelectedId] = useState<string | null>(null);
    const [selectedEdgeId, setSelectedEdgeId] = useState<string | null>(null);
    const [error, setError] = useState("");
    const [flowNodes, setFlowNodes, onNodesChange] = useNodesState<FlowNode>([]);
    const [flowInstance, setFlowInstance] = useState<ReactFlowInstance<FlowNode, Edge> | null>(null);
    const centeredGraphKey = useRef("");
    const requestedRunId = params.get("runId") ?? "";
    const activeRun = runs.find((item) => item.id === runId) ?? null;
    const projectsLoading = !projectsLoaded;
    const runsLoading = Boolean(projectId && loadedRunsProjectId !== projectId);
    const graphKey = projectId && runId ? `${projectId}:${runId}` : "";
    const graphLoading = Boolean(graphKey && loadedGraphKey !== graphKey);

    useEffect(() => {
        let alive = true;
        getProjects().then((items) => {
            if (!alive) return;
            setProjects(items);
            if (items[0]) {
                setParams((current) => {
                    if (current.get("projectId")) return current;
                    const next = new URLSearchParams(current);
                    next.set("projectId", items[0].id);
                    return next;
                }, { replace: true });
            }
        }).catch((reason: unknown) => {
            if (alive) setError(getApiErrorMessage(reason));
        }).finally(() => {
            if (alive) setProjectsLoaded(true);
        });
        return () => { alive = false; };
    }, [setParams]);

    useEffect(() => {
        if (!projectId) return;
        let alive = true;
        let initialLoad = true;
        const load = async () => {
            try {
                const items = await getAdversarialRuns(projectId);
                if (!alive) return;
                setRuns(items);
                setRunId((current) => current && items.some((item) => item.id === current)
                    ? current : requestedRunId && items.some((item) => item.id === requestedRunId)
                        ? requestedRunId : items[0]?.id ?? "");
            } catch (reason: unknown) {
                if (alive) setError(getApiErrorMessage(reason));
            } finally {
                if (alive && initialLoad) {
                    initialLoad = false;
                    setLoadedRunsProjectId(projectId);
                }
            }
        };
        void load();
        const interval = window.setInterval(() => { void load(); }, 3500);
        return () => { alive = false; window.clearInterval(interval); };
    }, [projectId, requestedRunId]);

    useEffect(() => {
        if (!projectId || !runId) return;
        let alive = true;
        let initialLoad = true;
        const load = async () => {
            try {
                const result = await getAdversarialGraph(projectId, runId);
                if (alive) setGraph((current) => JSON.stringify(current) === JSON.stringify(result) ? current : result);
            } catch (reason: unknown) {
                if (alive) setError(getApiErrorMessage(reason));
            } finally {
                if (alive && initialLoad) {
                    initialLoad = false;
                    setLoadedGraphKey(`${projectId}:${runId}`);
                }
            }
        };
        void load();
        const interval = window.setInterval(() => { void load(); }, 5000);
        return () => { alive = false; window.clearInterval(interval); };
    }, [projectId, runId]);

    const visibleGraph = useMemo<AdversarialGraph>(() => {
        if (!graph || graph.runId !== runId) return { projectId, runId, nodes: [], edges: [] };
        const source = graph.nodes.find((node) => node.type === "RUN");
        const matchingFindings = new Set(graph.nodes.filter((node) => node.type === "FINDING")
            .filter((node) => {
                const nodeAnalysts = Array.isArray(node.data.analysts)
                    ? node.data.analysts.map(String)
                    : [value(node.data, "analyst")];
                return (analyst === "ALL" || nodeAnalysts.includes(analyst))
                    && (severity === "ALL" || value(node.data, "severity") === severity)
                    && (review === "ALL" || value(node.data, "reviewStatus") === review);
            }).map((node) => node.id));
        const matchingResponses = new Set(graph.edges
            .filter((edge) => edge.relationshipType === "RESPONDED_TO" && matchingFindings.has(edge.target))
            .map((edge) => edge.source));
        const allowed = new Set([...(source ? [source.id] : []), ...matchingFindings, ...matchingResponses]);
        return {
            projectId: graph.projectId,
            runId: graph.runId,
            nodes: graph.nodes.filter((node) => allowed.has(node.id)),
            edges: graph.edges.filter((edge) =>
                (edge.relationshipType === "PRODUCED" && source?.id === edge.source
                    && matchingFindings.has(edge.target))
                || (edge.relationshipType === "RESPONDED_TO"
                    && matchingResponses.has(edge.source) && matchingFindings.has(edge.target))),
        };
    }, [graph, runId, projectId, analyst, severity, review]);

    const layoutNodes = useMemo(() => makeLayoutNodes(visibleGraph), [visibleGraph]);
    useEffect(() => setFlowNodes(layoutNodes), [layoutNodes, setFlowNodes]);
    useEffect(() => {
        if (!flowInstance || layoutNodes.length === 0) return;
        const key = `${projectId}:${runId}`;
        if (centeredGraphKey.current === key) return;
        const source = layoutNodes.find((node) => node.data.nodeType === "RUN");
        if (!source) return;
        const measuredSource = flowInstance.getNode(source.id);
        void flowInstance.setCenter(
            source.position.x + (measuredSource?.width ?? GRAPH_NODE_WIDTH) / 2,
            source.position.y + (measuredSource?.height ?? GRAPH_NODE_HEIGHT) / 2,
            { zoom: 0.25, duration: 0 },
        );
        centeredGraphKey.current = key;
    }, [flowInstance, layoutNodes, projectId, runId]);
    const displayedFlowNodes = flowNodes.length === layoutNodes.length
        && flowNodes.every((node, index) => node.id === layoutNodes[index]?.id)
        ? flowNodes : layoutNodes;
    const layoutPositions = useMemo(() => new Map<string, Point>(
        layoutNodes.map((node) => [node.id, node.position]),
    ), [layoutNodes]);
    const [handleSnapshot, setHandleSnapshot] = useState<{
        source: FlowNode[];
        positions: Map<string, Point>;
    } | null>(null);
    const handlePositions = handleSnapshot?.source === layoutNodes
        ? handleSnapshot.positions
        : layoutPositions;
    const dragPhysics = useNodeDragPhysics<FlowNode>({
        nodes: displayedFlowNodes,
        setNodes: setFlowNodes,
        fallbackSize: () => ({ width: 225, height: 110 }),
        onSettled: (positions) => setHandleSnapshot({ source: layoutNodes, positions }),
        resetKey: layoutNodes,
    });
    const handleNodesChange = useCallback<OnNodesChange<FlowNode>>((changes) => {
        onNodesChange(changes);
        dragPhysics.settleSoon();
    }, [onNodesChange, dragPhysics]);
    const visibleNodeIds = new Set(visibleGraph.nodes.map((node) => node.id));
    const selectedNode = visibleGraph.nodes.find((node) => node.id === selectedId) ?? null;
    const selectedEdge = visibleGraph.edges.find((edge) => edge.id === selectedEdgeId) ?? null;
    const hasVisibleFindings = visibleGraph.nodes.some((node) => node.type === "FINDING");
    const connectedEdges = selectedNode
        ? visibleGraph.edges.filter((edge) => edge.source === selectedNode.id || edge.target === selectedNode.id)
        : [];
    const flowEdges = useMemo(
        () => makeFlowEdges(visibleGraph, handlePositions, selectedId, selectedEdgeId),
        [visibleGraph, handlePositions, selectedId, selectedEdgeId],
    );
    const styledNodes = displayedFlowNodes.map((node) => {
        const data = node.data as FlowData;
        const status = value(data, "reviewStatus") || value(data, "status");
        const severityValue = value(data, "severity");
        const selected = selectedId === node.id;
        const adjacent = selectedId && visibleGraph.edges.some((edge) =>
            (edge.source === selectedId && edge.target === node.id)
            || (edge.target === selectedId && edge.source === node.id),
        );
        return {
            ...node,
            className: `adversarial-flow__node${selected ? " adversarial-flow__node--selected" : selectedId && !adjacent ? " adversarial-flow__node--dimmed" : ""}${status ? ` adversarial-flow__node--${status.toLowerCase()}` : ""}${severityValue ? ` adversarial-flow__node--${severityValue.toLowerCase()}` : ""}`,
        };
    }).filter((node) => visibleNodeIds.has(node.id));

    return <main className="adversarial-graph-page">
        <header className="adversarial-graph-header">
            <div><h1>Adversarial graph</h1><p>One original source branches to each adversarial finding. Select a finding to inspect its evidence, review history, human responses, and any approved brief patch.</p></div>
            <label>Project<select value={projectId} disabled={projectsLoading || projects.length === 0} onChange={(event) => setParams({ projectId: event.target.value })}>
                <option value="">Select a project</option>{projects.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
            </select></label>
        </header>
        {error && <div className="adversarial-graph-error" role="alert"><AlertCircle size={17}/>{error}</div>}
        {projectsLoading || (Boolean(projectId) && runsLoading) ? <section className="adversarial-graph-loading" role="status" aria-label="Loading adversarial runs">
            <Skeleton width="32%" height={17}/><Skeleton width="64%" height={11}/>
            <div className="adversarial-graph-loading__cards">{[0, 1, 2].map((item) => <div key={item}><Skeleton width="58%" height={11}/><Skeleton width="84%" height={9}/><Skeleton width="72%" height={9}/></div>)}</div>
        </section> : !projectId || runs.length === 0 ? <section className="adversarial-graph-empty"><ShieldAlert size={26}/><h2>No adversarial runs yet</h2><p>Start an analysis from the Adversarial Testing workspace to populate this graph.</p></section> : <>
            <section className="adversarial-graph-toolbar" aria-label="Graph filters">
                <label>Run<select value={runId} onChange={(event) => { setRunId(event.target.value); setSelectedId(null); setSelectedEdgeId(null); }}>
                    {runs.map((item) => <option key={item.id} value={item.id}>{new Date(item.createdAt).toLocaleString()} · {item.status}</option>)}
                </select></label>
                <label>Analyst<select value={analyst} onChange={(event) => setAnalyst(event.target.value)}><option value="ALL">All analysts</option>{["EDGE_CASE", "SECURITY", "FAILURE", "FEASIBILITY"].map((item) => <option key={item}>{item}</option>)}</select></label>
                <label>Severity<select value={severity} onChange={(event) => setSeverity(event.target.value)}><option value="ALL">All severity levels</option>{["HIGH", "MEDIUM", "LOW"].map((item) => <option key={item}>{item}</option>)}</select></label>
                <label>Review status<select value={review} onChange={(event) => setReview(event.target.value)}><option value="ALL">All review states</option>{["PENDING", "ACCEPTED", "REJECTED", "ADDRESSED"].map((item) => <option key={item}>{item}</option>)}</select></label>
                <span className={`adversarial-run-state adversarial-run-state--${activeRun?.status.toLowerCase()}`}>{activeRun?.status.replaceAll("_", " ")}</span>
            </section>
            {graphLoading ? <section className="adversarial-graph-workspace adversarial-graph-workspace--loading" role="status" aria-label="Loading adversarial graph">
                <div className="adversarial-graph-canvas"><div className="adversarial-graph-loading__canvas">
                    <Skeleton width={168} height={72}/><span className="adversarial-graph-loading__spoke"/><Skeleton width={182} height={88}/>
                </div></div>
                <aside className="adversarial-graph-inspector"><Skeleton width="46%" height={15}/><Skeleton width="78%" height={22}/><Skeleton width="100%" height={64}/><Skeleton width="72%" height={10}/><Skeleton width="92%" height={10}/></aside>
            </section> : <section className="adversarial-graph-workspace">
                <div className="adversarial-graph-canvas" aria-label="Adversarial relationship graph">
                    {styledNodes.length > 0 ? <><ReactFlow nodes={styledNodes} edges={flowEdges} nodeTypes={nodeTypes}
                        onNodesChange={handleNodesChange}
                        onNodeDragStart={(_, node, nodes) => dragPhysics.dragStart(nodes.length > 0 ? nodes : [node])}
                        onNodeDrag={(_, node, nodes) => dragPhysics.drag(nodes.length > 0 ? nodes : [node])}
                        onNodeDragStop={(_, node, nodes) => dragPhysics.dragStop(nodes.length > 0 ? nodes : [node])}
                        onInit={setFlowInstance}
                        onNodeClick={(_, node) => { setSelectedId(node.id); setSelectedEdgeId(null); }}
                        onEdgeClick={(_, edge) => { setSelectedEdgeId(edge.id); setSelectedId(null); }}
                        onPaneClick={() => { setSelectedId(null); setSelectedEdgeId(null); }}
                        minZoom={0.2} maxZoom={1.6} nodesDraggable nodesConnectable={false} edgesReconnectable={false}>
                        <Background color="var(--color-border)" gap={22} size={1}/><Controls position="bottom-left"/>
                    </ReactFlow>
                    {!hasVisibleFindings && <p className="adversarial-graph-empty-hint">
                        {(activeRun?.findings.length ?? 0) === 0
                            ? activeRun?.status === "COMPLETED"
                                ? "Analysis completed successfully with no findings."
                                : "Adversarial findings will branch from the source as analysts finish."
                            : "No findings match these filters."}
                    </p>}
                    </> : <p className="adversarial-graph-empty-hint">The original source is not available for this run.</p>}
                </div>
                <aside className="adversarial-graph-inspector" aria-label="Adversarial graph inspector">
                    {selectedEdge ? <>
                        <div className="adversarial-inspector-heading"><span>Relationship</span><h2>{selectedEdge.relationshipType.replaceAll("_", " ")}</h2></div>
                        <InspectorField label="From" value={visibleGraph.nodes.find((node) => node.id === selectedEdge.source)?.label ?? selectedEdge.source}/>
                        <InspectorField label="To" value={visibleGraph.nodes.find((node) => node.id === selectedEdge.target)?.label ?? selectedEdge.target}/>
                        <InspectorField label="Relationship details" value={selectedEdge.reason}/>
                        <div className="adversarial-inspector-actions">
                            <button onClick={() => { setSelectedEdgeId(null); setSelectedId(selectedEdge.source); }}>Inspect source</button>
                            <button onClick={() => { setSelectedEdgeId(null); setSelectedId(selectedEdge.target); }}>Inspect target</button>
                        </div>
                    </> : selectedNode ? <>
                        <div className="adversarial-inspector-heading">
                            <span>{selectedNode.type.replaceAll("_", " ")}</span><h2>{selectedNode.label}</h2>
                        </div>
                        {renderNodeDetails(selectedNode, projectId, graph)}
                        {connectedEdges.length > 0 && <section className="adversarial-inspector-links">
                            <h3>Graph relationships</h3><ul>{connectedEdges.map((edge) => <li key={edge.id}>
                                <button onClick={() => { setSelectedId(null); setSelectedEdgeId(edge.id); }}>{edge.relationshipType.replaceAll("_", " ")}</button>
                                {edge.reason && <span>{edge.reason}</span>}
                            </li>)}</ul>
                        </section>}
                    </> : <div className="adversarial-graph-inspector-empty"><Network size={22}/><p>Select a graph node or relationship to inspect its provenance.</p></div>}
                </aside>
            </section>}
        </>}
    </main>;
}

function renderNodeDetails(node: AdversarialGraphNode, projectId: string, sourceGraph: AdversarialGraph | null) {
    const data = node.data;
    switch (node.type) {
        case "RUN": {
            const sourceVersion = sourceGraph?.nodes.find((item) =>
                item.type === "BRIEF_VERSION" && value(item.data, "role") === "RUN_CONTEXT");
            return <><InspectorField label="Run status" value={value(data, "status")}/>
                <InspectorField label="Created" value={displayTime(value(data, "createdAt"))}/>
                <InspectorField label="Completed" value={displayTime(value(data, "completedAt"))}/>
                <InspectorField label="Context hash" value={value(data, "contentHash")}/>
                {sourceVersion && <section className="adversarial-inspector-history">
                    <h3>Original brief source</h3>
                    <InspectorField label="Version" value={`v${value(sourceVersion.data, "versionLabel")}`}/>
                    <InspectorField label="Summary" value={value(sourceVersion.data, "changeSummary")}/>
                    <Link className="adversarial-provenance-link" to={`/history?projectId=${projectId}&versionNumber=${value(sourceVersion.data, "versionNumber")}`}>Inspect source version</Link>
                </section>}</>;
        }
        case "ANALYST":
            return <><InspectorField label="Execution status" value={value(data, "status")}/>
                <InspectorField label="Findings" value={value(data, "findingCount")}/>
                <InspectorField label="Attempts" value={value(data, "attempts")}/>
                <InspectorField label="Completed" value={displayTime(value(data, "completedAt"))}/>
                <InspectorField label="Failure details" value={value(data, "failureMessage")}/></>;
        case "FINDING": {
            const evidenceNodes = (sourceGraph?.edges ?? [])
                .filter((edge) => edge.source === node.id && edge.relationshipType === "SUPPORTED_BY")
                .map((edge) => sourceGraph?.nodes.find((item) => item.id === edge.target))
                .filter((item): item is AdversarialGraphNode => item?.type === "EVIDENCE");
            const decisions = (sourceGraph?.edges ?? [])
                .filter((edge) => edge.source === node.id && edge.relationshipType === "HAS_DECISION")
                .map((edge) => sourceGraph?.nodes.find((item) => item.id === edge.target))
                .filter((item): item is AdversarialGraphNode => item?.type === "DECISION")
                .sort((left, right) => value(left.data, "reviewedAt").localeCompare(value(right.data, "reviewedAt")));
            return <><span className={`adversarial-review-state adversarial-review-state--${value(data, "reviewStatus").toLowerCase()}`}>{value(data, "reviewStatus")}</span>
                <InspectorField label="Severity / priority" value={`${value(data, "severity")} / ${value(data, "priority")}`}/>
                <InspectorField label="Likelihood / confidence" value={`${value(data, "likelihood")} / ${value(data, "confidence")}`}/>
                <InspectorField label="AI reasoning" value={value(data, "reasoning")}/>
                <InspectorField label="Risk basis" value={value(data, "riskBasis")}/>
                <InspectorField label="Analysts" value={Array.isArray(data.analysts) ? data.analysts.join(", ") : ""}/>
                <InspectorField label="Current resolution" value={value(data, "resolution")}/>
                <InspectorField label="Current resolution reviewer" value={value(data, "resolutionActorEmail")}/>
                <InspectorField label="Current resolution time" value={displayTime(value(data, "resolutionAt"))}/>
                {value(data, "resolutionBriefVersionId") && <InspectorField label="Resolution brief version ID" value={value(data, "resolutionBriefVersionId")}/>}
                {evidenceNodes.length > 0 && <section className="adversarial-inspector-history">
                    <h3>Supporting evidence</h3>
                    {evidenceNodes.map((item) => <blockquote className="adversarial-inspector-quote" key={item.id}>{value(item.data, "excerpt")}</blockquote>)}
                </section>}
                {decisions.length > 0 && <section className="adversarial-inspector-history">
                    <h3>Review history</h3>
                    {decisions.map((decision) => {
                        const patchEdge = sourceGraph?.edges.find((edge) =>
                            edge.source === decision.id && edge.relationshipType === "PRODUCED");
                        const patch = sourceGraph?.nodes.find((item) => item.id === patchEdge?.target);
                        const patchDetails = patch?.data.patchDetails;
                        return <article className="adversarial-decision-detail" key={decision.id}>
                            <span className={`adversarial-review-state adversarial-review-state--${value(decision.data, "status").toLowerCase()}`}>{value(decision.data, "status")}</span>
                            <InspectorField label="Explanation" value={value(decision.data, "explanation")}/>
                            <InspectorField label="Reviewer" value={`${value(decision.data, "reviewerName")}${value(decision.data, "reviewerEmail") ? ` · ${value(decision.data, "reviewerEmail")}` : ""}`}/>
                            <InspectorField label="Decision time" value={displayTime(value(decision.data, "reviewedAt"))}/>
                            {patch && <>
                                <InspectorField label="Approved brief patch" value={`v${value(patch.data, "versionLabel")} · ${value(patch.data, "changeSummary")}`}/>
                                {patchDetails != null && <pre>{typeof patchDetails === "string" ? patchDetails : JSON.stringify(patchDetails, null, 2)}</pre>}
                                <Link className="adversarial-provenance-link" to={`/history?projectId=${projectId}&versionNumber=${value(patch.data, "versionNumber")}`}>Inspect approved patch</Link>
                            </>}
                        </article>;
                    })}
                </section>}</>;
        }
        case "REQUIREMENT":
            return <><InspectorField label="Description" value={value(data, "description")}/>
                <Link className="adversarial-provenance-link" to={`/graph?projectId=${projectId}&requirementId=${value(data, "requirementId")}`}>Open requirement in Provenance Graph</Link></>;
        case "EVIDENCE":
            return <><InspectorField label="Source" value={value(data, "origin")}/><blockquote className="adversarial-inspector-quote">{value(data, "excerpt")}</blockquote></>;
        case "MITIGATION":
            return <><InspectorField label="Source" value={value(data, "origin")}/><InspectorField label="Approval" value="Suggested mitigation; not a recorded implementation"/></>;
        case "DECISION":
            return <><span className={`adversarial-review-state adversarial-review-state--${value(data, "status").toLowerCase()}`}>{value(data, "status")}</span>
                <InspectorField label="Decision explanation / resolution" value={value(data, "explanation")}/>
                <InspectorField label="Reviewer" value={`${value(data, "reviewerName")}${value(data, "reviewerEmail") ? ` · ${value(data, "reviewerEmail")}` : ""}`}/>
                <InspectorField label="Decision time" value={displayTime(value(data, "reviewedAt"))}/></>;
        case "REVIEWER":
            return <><InspectorField label="Name" value={value(data, "displayName")}/><InspectorField label="Email" value={value(data, "email")}/></>;
        case "HUMAN_RESPONSE":
            return <><InspectorField label="Human-authored response" value={value(data, "text")}/>
                <InspectorField label="Provided by" value={`${value(data, "authorName")}${value(data, "authorEmail") ? ` · ${value(data, "authorEmail")}` : ""}`}/>
                <InspectorField label="Provided at" value={displayTime(value(data, "authoredAt"))}/>
                <InspectorField label="Decision" value={value(data, "status")}/></>;
        case "BRIEF_VERSION":
        case "BRIEF_PATCH": {
            const patchDetails = data.patchDetails;
            return <><InspectorField label="Version" value={`v${value(data, "versionLabel")}`}/>
                <InspectorField label="Change summary" value={value(data, "changeSummary")}/>
                <InspectorField label="Recorded at" value={displayTime(value(data, "createdAt"))}/>
                {patchDetails != null && <section><h3>Approved patch details</h3><pre>{typeof patchDetails === "string" ? patchDetails : JSON.stringify(patchDetails, null, 2)}</pre></section>}
                <Link className="adversarial-provenance-link" to={`/history?projectId=${projectId}&versionNumber=${value(data, "versionNumber")}`}>Inspect version in Brief history</Link></>;
        }
        default:
            return null;
    }
}

function InspectorField({ label, value: fieldValue }: { label: string; value: string | null }) {
    return <div className="adversarial-inspector-field"><span>{label}</span><p>{fieldValue || "Not recorded"}</p></div>;
}

export default AdversarialGraphPage;
