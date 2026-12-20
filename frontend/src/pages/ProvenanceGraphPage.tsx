import { useEffect, useMemo, useState } from "react";
import {
    Background,
    Controls,
    Handle,
    MarkerType,
    Position,
    ReactFlow,
    type Edge,
    type Node,
    type NodeProps,
    type NodeTypes,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import { AlertCircle, CircleHelp, GitBranch } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import {
    getApiErrorMessage,
    getProjectEvidence,
    getProjectGraph,
    getProjects,
    getProjectVersion,
    getProjectVersions,
} from "../services/projectApi";
import type {
    BriefVersionResponse,
    BriefVersionSummary,
    EvidenceResponse,
    GraphNodeResponse,
    GraphNodeType,
    ProjectGraphResponse,
    ProjectSummary,
} from "../types/api";
import "./ProvenanceGraphPage.css";

type FlowNodeData = Record<string, unknown> & {
    label: string;
    nodeType: GraphNodeType;
};

type FlowNode = Node<FlowNodeData>;
type NodeComponentProps = NodeProps<FlowNode>;

const EMPTY_EVIDENCE: EvidenceResponse[] = [];
const EMPTY_VERSIONS: BriefVersionSummary[] = [];

const flowNodeType: Record<GraphNodeType, string> = {
    SOURCE: "sourceNode",
    REQUIREMENT: "requirementNode",
    EVIDENCE: "evidenceNode",
    CLARIFICATION: "clarificationNode",
    DECISION: "decisionNode",
    SCOPE_CHANGE: "scopeChangeNode",
};

function stringValue(data: Record<string, unknown>, key: string): string | null {
    const value = data[key];
    return typeof value === "string" ? value : null;
}

function GraphNodeCard({ data }: NodeComponentProps) {
    const typeLabel = data.nodeType.toLowerCase();
    const status = stringValue(data, "status");
    const approval = stringValue(data, "approvalStatus");
    const lifecycle = stringValue(data, "lifecycleStatus");
    const classificationClass = data.nodeType === "REQUIREMENT" && status
        ? `provenance-node--classification-${status.toLowerCase()}`
        : "";

    return (
        <div className={`provenance-node provenance-node--${typeLabel} ${classificationClass}`}>
            <Handle type="target" position={Position.Left} />
            <div className="provenance-node__heading">
                <span>{data.nodeType}</span>
                {approval && <span className="provenance-node__approval">{approval}</span>}
            </div>
            <strong>{data.label}</strong>
            {status && <span className="provenance-node__status">{status}</span>}
            {lifecycle && (
                <span className="provenance-node__status">
                    Evidence: {lifecycle.toLowerCase().replace(/_/g, " ")}
                </span>
            )}
            <Handle type="source" position={Position.Right} />
        </div>
    );
}

const nodeTypes: NodeTypes = {
    sourceNode: GraphNodeCard,
    requirementNode: GraphNodeCard,
    evidenceNode: GraphNodeCard,
    clarificationNode: GraphNodeCard,
    decisionNode: GraphNodeCard,
    scopeChangeNode: GraphNodeCard,
};

interface LoadedProjectData {
    projectId: string;
    graph: ProjectGraphResponse;
    evidence: EvidenceResponse[];
    versions: BriefVersionSummary[];
}

interface LoadedNodeHistory {
    projectId: string;
    nodeId: string;
    versions: BriefVersionResponse[];
}

interface ProjectLoadError {
    projectId: string;
    message: string;
}

interface HistoryLoadError {
    projectId: string;
    nodeId: string;
    message: string;
}

function makeFlowNodes(nodes: GraphNodeResponse[]): FlowNode[] {
    const columnForType: Record<GraphNodeType, number> = {
        SOURCE: 0,
        REQUIREMENT: 1,
        EVIDENCE: 2,
        CLARIFICATION: 2,
        DECISION: 3,
        SCOPE_CHANGE: 1,
    };
    const rowByColumn = new Map<number, number>();

    return nodes.map((node) => {
        const column = columnForType[node.type];
        const row = rowByColumn.get(column) ?? 0;
        rowByColumn.set(column, row + 1);
        const data: FlowNodeData = {
            ...node.data,
            label: node.label,
            nodeType: node.type,
        };
        return {
            id: node.id,
            type: flowNodeType[node.type],
            position: { x: 45 + column * 300, y: 40 + row * 170 },
            data,
            draggable: false,
        };
    });
}

function makeFlowEdges(graph: ProjectGraphResponse | null): Edge[] {
    if (!graph) {
        return [];
    }

    return graph.edges.map((edge) => ({
        id: edge.id,
        source: edge.source,
        target: edge.target,
        type: "smoothstep",
        label: edge.relationType.replaceAll("_", " "),
        markerEnd: { type: MarkerType.ArrowClosed },
        style: { stroke: "#9aa2b5", strokeWidth: 1.5 },
        labelStyle: { fill: "#626b7d", fontSize: 10, fontWeight: 600 },
        data: { reason: edge.reason, relationType: edge.relationType },
    }));
}

function getNumber(data: Record<string, unknown>, key: string): number | null {
    const value = data[key];
    return typeof value === "number" ? value : null;
}

function sourceExcerpt(source: string, start: number, end: number) {
    const codePoints = Array.from(source);
    if (start < 0 || end < start || end > codePoints.length) {
        return null;
    }

    return {
        before: codePoints.slice(Math.max(0, start - 52), start).join(""),
        selected: codePoints.slice(start, end).join(""),
        after: codePoints.slice(end, end + 52).join(""),
    };
}

function describeVersion(
    node: GraphNodeResponse,
    version: BriefVersionResponse,
): string {
    const snapshot = version.snapshot;
    if (node.type === "REQUIREMENT") {
        const requirement = snapshot.requirements?.find(
            (item) => item.id === node.id,
        );
        return requirement
            ? `${requirement.title} · ${requirement.status} · ${requirement.approvalStatus}`
            : "Not present in this version";
    }
    if (node.type === "EVIDENCE") {
        const evidence = snapshot.requirements
            ?.flatMap((requirement) => requirement.evidence ?? [])
            .find((item) => item.id === node.id);
        return evidence?.sourceText ?? "Not present in this version";
    }
    if (node.type === "CLARIFICATION") {
        const clarification = snapshot.clarifications?.find(
            (item) => item.id === node.id,
        );
        return clarification
            ? `${clarification.status}: ${clarification.answer ?? clarification.question}`
            : "Not present in this version";
    }
    if (node.type === "DECISION") {
        const decision = snapshot.decisions?.find((item) => item.id === node.id);
        return decision
            ? `${decision.approvalStatus}: ${decision.decisionText}`
            : "Not present in this version";
    }
    return "Source request";
}

function ProvenanceGraphPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const projectId = searchParams.get("projectId") ?? "";
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoading, setProjectsLoading] = useState(true);
    const [projectError, setProjectError] = useState<string | null>(null);
    const [loadedProject, setLoadedProject] = useState<LoadedProjectData | null>(null);
    const [graphError, setGraphError] = useState<ProjectLoadError | null>(null);
    const [nodeHistory, setNodeHistory] = useState<LoadedNodeHistory | null>(null);
    const [historyError, setHistoryError] = useState<HistoryLoadError | null>(null);
    const [selectedNodeId, setSelectedNodeId] = useState<string | null>(null);

    useEffect(() => {
        let active = true;
        getProjects()
            .then((result) => {
                if (active) {
                    setProjects(result);
                    setProjectError(null);
                }
            })
            .catch((cause: unknown) => {
                if (active) {
                    setProjectError(getApiErrorMessage(cause));
                }
            })
            .finally(() => {
                if (active) {
                    setProjectsLoading(false);
                }
            });

        return () => {
            active = false;
        };
    }, []);

    useEffect(() => {
        if (!projectId) {
            return;
        }

        let active = true;
        Promise.all([
            getProjectGraph(projectId),
            getProjectEvidence(projectId),
            getProjectVersions(projectId),
        ])
            .then(([projectGraph, projectEvidence, projectVersions]) => {
                if (!active) {
                    return;
                }
                setLoadedProject({
                    projectId,
                    graph: projectGraph,
                    evidence: projectEvidence,
                    versions: projectVersions,
                });
                setGraphError(null);
                setSelectedNodeId(
                    projectGraph.nodes.find((node) => node.type === "REQUIREMENT")?.id
                    ?? projectGraph.nodes[0]?.id
                    ?? null,
                );
            })
            .catch((cause: unknown) => {
                if (active) {
                    setGraphError({
                        projectId,
                        message: getApiErrorMessage(cause),
                    });
                }
            });

        return () => {
            active = false;
        };
    }, [projectId]);

    const activeProject = loadedProject?.projectId === projectId
        ? loadedProject
        : null;
    const graph = activeProject?.graph ?? null;
    const evidence = activeProject?.evidence ?? EMPTY_EVIDENCE;
    const versions = activeProject?.versions ?? EMPTY_VERSIONS;
    const activeGraphError = graphError?.projectId === projectId
        ? graphError.message
        : null;
    const projectDataLoading = Boolean(projectId)
        && activeProject === null
        && activeGraphError === null;
    const flowNodes = useMemo(
        () => makeFlowNodes(graph?.nodes ?? []),
        [graph],
    );
    const flowEdges = useMemo(() => makeFlowEdges(graph), [graph]);
    const selectedNode = graph?.nodes.find((node) => node.id === selectedNodeId) ?? null;
    const selectedNodeIdForHistory = selectedNode?.id ?? null;

    useEffect(() => {
        if (!projectId || !selectedNodeIdForHistory || versions.length === 0) {
            return;
        }

        let active = true;
        Promise.all(versions.map((version) =>
            getProjectVersion(projectId, version.versionNumber),
        ))
            .then((result) => {
                if (active) {
                    setNodeHistory({
                        projectId,
                        nodeId: selectedNodeIdForHistory,
                        versions: result,
                    });
                }
            })
            .catch((cause: unknown) => {
                if (active) {
                    setHistoryError({
                        projectId,
                        nodeId: selectedNodeIdForHistory,
                        message: getApiErrorMessage(cause),
                    });
                }
            });

        return () => {
            active = false;
        };
    }, [projectId, selectedNodeIdForHistory, versions]);

    const project = projects.find((item) => item.id === projectId);
    const sourceNode = graph?.nodes.find((node) => node.type === "SOURCE");
    const originalRequest = sourceNode
        ? stringValue(sourceNode.data, "originalRequest") ?? ""
        : "";
    const evidenceRecord = selectedNode?.type === "EVIDENCE"
        ? evidence.find((item) => item.id === selectedNode.id)
        : undefined;
    const selectedText = evidenceRecord?.sourceText
        ?? (selectedNode ? stringValue(selectedNode.data, "sourceText") : null);
    const startOffset = evidenceRecord?.startOffset
        ?? (selectedNode ? getNumber(selectedNode.data, "startOffset") : null);
    const endOffset = evidenceRecord?.endOffset
        ?? (selectedNode ? getNumber(selectedNode.data, "endOffset") : null);
    const excerpt = selectedText !== null && startOffset !== null && endOffset !== null
        ? sourceExcerpt(originalRequest, startOffset, endOffset)
        : null;
    const connectedEdges = selectedNode
        ? (graph?.edges ?? []).filter((edge) =>
            edge.source === selectedNode.id || edge.target === selectedNode.id)
        : [];
    const currentHistory = nodeHistory?.projectId === projectId
        && nodeHistory.nodeId === selectedNodeIdForHistory
        ? nodeHistory.versions
        : [];
    const currentHistoryError = historyError?.projectId === projectId
        && historyError.nodeId === selectedNodeIdForHistory
        ? historyError.message
        : null;
    const historyLoading = Boolean(selectedNode)
        && versions.length > 0
        && currentHistory.length === 0
        && currentHistoryError === null;

    function selectProject(value: string) {
        setSearchParams(value ? { projectId: value } : {});
    }

    return (
        <div className="provenance-page">
            <header className="provenance-page__header">
                <div>
                    <p className="provenance-page__eyebrow">TRACEABILITY</p>
                    <h1>Provenance graph</h1>
                    <p className="provenance-page__description">
                        See how persisted requirements connect to source evidence,
                        clarifications, and decisions.
                    </p>
                </div>
                <label className="provenance-project-picker">
                    <span>Project</span>
                    <select
                        value={projectId}
                        onChange={(event) => selectProject(event.target.value)}
                        disabled={projectsLoading || projects.length === 0}
                    >
                        <option value="">Select a project</option>
                        {projects.map((item) => (
                            <option key={item.id} value={item.id}>{item.name}</option>
                        ))}
                    </select>
                </label>
            </header>

            {projectError && (
                <div className="provenance-alert" role="alert">
                    <AlertCircle size={17} />
                    <span>{projectError}</span>
                </div>
            )}

            {projectsLoading || projectDataLoading ? (
                <div className="provenance-state" role="status">
                    Loading project graph…
                </div>
            ) : !projectId ? (
                <div className="provenance-state provenance-state--empty">
                    <GitBranch size={24} />
                    <h2>{projects.length ? "Choose a project" : "No saved projects yet"}</h2>
                    <p>
                        {projects.length
                            ? "Select a project to inspect its persisted provenance graph."
                            : "Create and analyze a brief first; its requirements and evidence will appear here."}
                    </p>
                    {projects.length === 0 && (
                        <Link to="/brief" className="provenance-link">
                            Start a project brief
                        </Link>
                    )}
                </div>
            ) : activeGraphError ? (
                <div className="provenance-alert" role="alert">
                    <AlertCircle size={17} />
                    <span>{activeGraphError}</span>
                </div>
            ) : graph ? (
                <>
                    <div className="provenance-summary">
                        <div>
                            <strong>{project?.name ?? "Project"}</strong>
                            <span>{graph.nodes.length} nodes · {graph.edges.length} relationships</span>
                        </div>
                        <div className="provenance-legend" aria-label="Graph legend">
                            <span><i className="legend-dot legend-dot--explicit" /> Explicit</span>
                            <span><i className="legend-dot legend-dot--inferred" /> Inferred</span>
                            <span><i className="legend-dot legend-dot--evidence" /> Evidence</span>
                        </div>
                    </div>
                    <div className="provenance-workspace">
                        <section className="provenance-canvas" aria-label="Project provenance graph">
                            {graph.nodes.length > 0 ? (
                                <ReactFlow
                                    nodes={flowNodes}
                                    edges={flowEdges}
                                    nodeTypes={nodeTypes}
                                    onNodeClick={(_, node) => setSelectedNodeId(node.id)}
                                    fitView
                                    fitViewOptions={{ padding: 0.18 }}
                                    minZoom={0.25}
                                    maxZoom={1.5}
                                    nodesDraggable={false}
                                    elementsSelectable
                                >
                                    <Background color="#e8eaf0" gap={22} size={1} />
                                    <Controls position="bottom-left" />
                                </ReactFlow>
                            ) : (
                                <div className="provenance-state provenance-state--empty">
                                    <p>This project has no graph nodes yet.</p>
                                </div>
                            )}
                        </section>

                        <aside className="evidence-inspector" aria-label="Evidence inspector">
                            {selectedNode ? (
                                <>
                                    <div className="inspector-heading">
                                        <span>{selectedNode.type}</span>
                                        <h2>{selectedNode.label}</h2>
                                    </div>
                                    {selectedNode.type === "REQUIREMENT" && (
                                        <>
                                            <InspectorField
                                                label="Description"
                                                value={stringValue(selectedNode.data, "description")}
                                            />
                                            <InspectorField
                                                label="Classification"
                                                value={stringValue(selectedNode.data, "status")}
                                            />
                                            <InspectorField
                                                label="Approval"
                                                value={stringValue(selectedNode.data, "approvalStatus")}
                                            />
                                        </>
                                    )}
                                    {selectedNode.type === "EVIDENCE" && (
                                        <div className="inspector-section">
                                            <h3>Exact source passage</h3>
                                            {selectedText ? (
                                                <blockquote className="evidence-quote">
                                                    {selectedText}
                                                </blockquote>
                                            ) : (
                                                <p className="inspector-muted">No source passage is stored.</p>
                                            )}
                                            <p className="evidence-offset">
                                                Code-point offsets: {startOffset ?? "—"}–{endOffset ?? "—"}
                                            </p>
                                            {excerpt && (
                                                <div className="source-context">
                                                    {excerpt.before}
                                                    <mark>{excerpt.selected}</mark>
                                                    {excerpt.after}
                                                </div>
                                            )}
                                        </div>
                                    )}
                                    {selectedNode.type === "SOURCE" && (
                                        <div className="inspector-section">
                                            <h3>Original client request</h3>
                                            <pre className="source-request">{originalRequest}</pre>
                                        </div>
                                    )}
                                    {selectedNode.type === "CLARIFICATION" && (
                                        <>
                                            <InspectorField
                                                label="Question"
                                                value={stringValue(selectedNode.data, "question")}
                                            />
                                            <InspectorField
                                                label="Context"
                                                value={stringValue(selectedNode.data, "context")}
                                            />
                                            <InspectorField
                                                label="Answer"
                                                value={stringValue(selectedNode.data, "answer")}
                                            />
                                            <InspectorField
                                                label="Status"
                                                value={stringValue(selectedNode.data, "status")}
                                            />
                                        </>
                                    )}
                                    {selectedNode.type === "DECISION" && (
                                        <>
                                            <InspectorField
                                                label="Decision"
                                                value={stringValue(selectedNode.data, "decisionText")}
                                            />
                                            <InspectorField
                                                label="Approval"
                                                value={stringValue(selectedNode.data, "approvalStatus")}
                                            />
                                        </>
                                    )}

                                    {connectedEdges.length > 0 && (
                                        <div className="inspector-section">
                                            <h3>Provenance links</h3>
                                            <ul className="provenance-links">
                                                {connectedEdges.map((edge) => (
                                                    <li key={edge.id}>
                                                        <strong>{edge.relationType.replaceAll("_", " ")}</strong>
                                                        {edge.reason && <span>{edge.reason}</span>}
                                                    </li>
                                                ))}
                                            </ul>
                                        </div>
                                    )}

                                    <div className="inspector-section">
                                        <h3 className="history-title">
                                            <GitBranch size={15} /> Version history
                                        </h3>
                                        {historyLoading ? (
                                            <p className="inspector-muted">Loading history…</p>
                                        ) : currentHistoryError ? (
                                            <p className="inspector-error">{currentHistoryError}</p>
                                        ) : versions.length > 0 ? (
                                            <ol className="version-history">
                                                {[...currentHistory]
                                                    .sort((a, b) => a.versionNumber - b.versionNumber)
                                                    .map((version) => (
                                                        <li key={version.id}>
                                                            <span className="version-history__number">
                                                                v{version.versionLabel}
                                                            </span>
                                                            <div>
                                                                <strong>
                                                                    {version.changeSummary ?? "Brief updated"}
                                                                </strong>
                                                                <span>{describeVersion(selectedNode, version)}</span>
                                                            </div>
                                                        </li>
                                                    ))}
                                            </ol>
                                        ) : (
                                            <p className="inspector-muted">No saved versions yet.</p>
                                        )}
                                    </div>
                                </>
                            ) : (
                                <div className="inspector-empty">
                                    <CircleHelp size={20} />
                                    <p>Select a node to inspect its evidence and history.</p>
                                </div>
                            )}
                        </aside>
                    </div>
                </>
            ) : null}
        </div>
    );
}

function InspectorField({ label, value }: { label: string; value: string | null }) {
    return (
        <div className="inspector-field">
            <span>{label}</span>
            <p>{value || "Not recorded"}</p>
        </div>
    );
}

export default ProvenanceGraphPage;
