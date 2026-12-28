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
    type OnNodesChange,
    type NodeTypes,
    type ReactFlowInstance,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import { AlertCircle, CircleHelp, GitBranch } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import Skeleton from "../components/ui/Skeleton";
import ProjectSelector from "../components/ui/ProjectSelector";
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
import { getLastOpenedProjectId } from "../utils/projectSelection";
import { useNodeDragPhysics } from "../hooks/useNodeDragPhysics";
import { useRefetchOnFocus } from "../hooks/useRefetchOnFocus";
import { apiDateTimeValue, formatIstDateTime, parseApiDate } from "../utils/dateTime";
import "./ProvenanceGraphPage.css";

type FlowNodeData = Record<string, unknown> & {
    label: string;
    nodeType: GraphNodeType | "RELATION" | "ANSWER";
};

type FlowNode = Node<FlowNodeData>;
type NodeComponentProps = NodeProps<FlowNode>;
type TreeNode = Omit<GraphNodeResponse, "type"> & {
    type: GraphNodeType | "RELATION" | "ANSWER";
};
interface TreeGraph {
    projectId: string;
    nodes: TreeNode[];
    edges: ProvenanceEdge[];
}

const EMPTY_EVIDENCE: EvidenceResponse[] = [];
const EMPTY_VERSIONS: BriefVersionSummary[] = [];

function getMostRecentlyModifiedProjectId(projects: ProjectSummary[]): string | null {
    let mostRecentProject: ProjectSummary | null = null;
    let mostRecentTimestamp = Number.NEGATIVE_INFINITY;

    for (const project of projects) {
        const updatedAt = parseApiDate(project.updatedAt)?.getTime() ?? Number.NaN;
        if (Number.isFinite(updatedAt) && updatedAt > mostRecentTimestamp) {
            mostRecentProject = project;
            mostRecentTimestamp = updatedAt;
        }
    }

    return mostRecentProject?.id ?? projects[0]?.id ?? null;
}

const flowNodeType: Record<GraphNodeType | "RELATION" | "ANSWER", string> = {
    SOURCE: "sourceNode",
    REQUIREMENT: "requirementNode",
    EVIDENCE: "evidenceNode",
    CLARIFICATION: "clarificationNode",
    DECISION: "decisionNode",
    SCOPE_CHANGE: "scopeChangeNode",
    RELATION: "relationNode",
    ANSWER: "answerNode",
};

function stringValue(data: Record<string, unknown>, key: string): string | null {
    const value = data[key];
    return typeof value === "string" ? value : null;
}

function centerWorkspaceInViewport(workspace: HTMLElement | null): void {
    if (!workspace) return;

    const scrollRoot = document.scrollingElement;
    const scrollTop = scrollRoot?.scrollTop ?? window.scrollY;
    const topbarHeight = document.querySelector<HTMLElement>(".topbar")
        ?.getBoundingClientRect().height ?? 0;
    const availableHeight = window.innerHeight - topbarHeight;
    const centeredTop = Math.max(
        topbarHeight + 8,
        topbarHeight + (availableHeight - workspace.getBoundingClientRect().height) / 2,
    );
    const target = Math.max(
        0,
        scrollTop + workspace.getBoundingClientRect().top - centeredTop,
    );

    if (scrollRoot) {
        scrollRoot.scrollTo({ top: target, behavior: "auto" });
    } else {
        window.scrollTo({ top: target, behavior: "auto" });
    }
}

function centerFlowOnOriginalRequest(
    instance: ReactFlowInstance<FlowNode, Edge>,
    nodes: FlowNode[],
): void {
    const sourceNode = nodes.find((node) => node.data.nodeType === "SOURCE");
    if (!sourceNode) {
        void instance.fitView({ padding: 0.18, duration: 180 });
        return;
    }

    const measuredNode = instance.getNode(sourceNode.id);
    const width = measuredNode?.width ?? 300;
    const height = measuredNode?.height ?? 120;
    void instance.setCenter(
        sourceNode.position.x + width / 2,
        sourceNode.position.y + height / 2,
        { zoom: 0.25, duration: 180 },
    );
}

function GraphNodeCard({ data }: NodeComponentProps) {
    const typeLabel = data.nodeType.toLowerCase();
    const status = stringValue(data, "status");
    const approval = stringValue(data, "approvalStatus");
    const reviewStatus = approval
        ?? stringValue(data, "reviewStatus")
        ?? stringValue(data, "requirementReviewStatus")
        ?? stringValue(data, "removalReviewStatus")
        ?? (data.nodeType === "ANSWER" ? "RESOLVED" : null);
    const normalizedReviewStatus = ["accepted", "answered", "resolved"].includes(
        reviewStatus?.toLowerCase() ?? "",
    )
        ? "approved"
        : reviewStatus?.toLowerCase();
    const lifecycle = stringValue(data, "lifecycleStatus");
    const sourceExcerpt = data.nodeType === "SOURCE"
        ? stringValue(data, "originalRequest")
        : null;
    const classificationClass = data.nodeType === "REQUIREMENT" && status
        ? `provenance-node--classification-${status.toLowerCase()}`
        : "";
    const reviewClass = normalizedReviewStatus
        ? `provenance-node--approval-${normalizedReviewStatus}`
        : "";
    const relationType = stringValue(data, "relationType");
    const relationClass = data.nodeType === "RELATION" && relationType
        ? `provenance-node--relation-${relationType.toLowerCase()}`
        : "";

    return (
        <div className={`provenance-node provenance-node--${typeLabel} ${classificationClass} ${reviewClass} ${relationClass}`}>
            <Handle type="target" position={Position.Top} id="target-top" />
            <Handle type="target" position={Position.Right} id="target-right" />
            <Handle type="target" position={Position.Bottom} id="target-bottom" />
            <Handle type="target" position={Position.Left} id="target-left" />
            <div className="provenance-node__heading">
                <span>{data.nodeType}</span>
                {reviewStatus && (
                    <span className="provenance-node__approval">{reviewStatus}</span>
                )}
            </div>
            <strong>{data.label}</strong>
            {data.nodeType === "ANSWER" && (
                <span className="provenance-node__answer">
                    {stringValue(data, "answer")}
                </span>
            )}
            {sourceExcerpt && (
                <span className="provenance-node__excerpt">{sourceExcerpt}</span>
            )}
            {status && <span className="provenance-node__status">{status}</span>}
            {lifecycle && (
                <span className="provenance-node__status">
                    Evidence: {lifecycle.toLowerCase().replace(/_/g, " ")}
                </span>
            )}
            <Handle type="source" position={Position.Top} id="source-top" />
            <Handle type="source" position={Position.Right} id="source-right" />
            <Handle type="source" position={Position.Bottom} id="source-bottom" />
            <Handle type="source" position={Position.Left} id="source-left" />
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
    relationNode: GraphNodeCard,
    answerNode: GraphNodeCard,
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

type ProvenanceEdge = ProjectGraphResponse["edges"][number];

function makeTreeGraph(graph: ProjectGraphResponse | null): TreeGraph {
    if (!graph) {
        return { projectId: "", nodes: [], edges: [] };
    }

    const nodes: TreeNode[] = graph.nodes.filter((node) =>
        node.type !== "EVIDENCE" && node.type !== "SCOPE_CHANGE");
    const nodeById = new Map(nodes.map((node) => [node.id, node]));
    const source = nodes.find((node) => node.type === "SOURCE");
    const parented = new Set<string>();
    const edges: ProvenanceEdge[] = [];

    function connect(
        parentId: string | undefined,
        child: TreeNode,
        relationType: string,
        reason: string | null = null,
        id = `tree-${child.id}`,
    ) {
        if (!parentId || parentId === child.id || parented.has(child.id)) {
            return;
        }
        edges.push({
            id,
            source: parentId,
            target: child.id,
            relationType,
            reason,
        });
        parented.add(child.id);
    }

    const requirements = nodes.filter((node) => node.type === "REQUIREMENT");
    requirements.forEach((requirement) => {
        connect(source?.id, requirement, "EXTRACTED_FROM");
    });

    nodes.filter((node) => node.type === "CLARIFICATION").forEach((clarification) => {
        const relation = graph.edges.find((edge) =>
            edge.relationType === "CLARIFIED_BY"
            && edge.target === clarification.id
            && nodeById.get(edge.source)?.type === "REQUIREMENT");
        const requirementId = relation?.source
            ?? stringValue(clarification.data, "requirementId")
            ?? source?.id;
        connect(
            requirementId,
            clarification,
            relation?.relationType ?? "CLARIFIED_BY",
            relation?.reason ?? null,
        );
    });

    const resolvedAnswers = new Map<string, string>();
    nodes.filter((node) => node.type === "CLARIFICATION").forEach((clarification) => {
        const answer = stringValue(clarification.data, "answer");
        const status = stringValue(clarification.data, "status")?.toUpperCase();
        if (status !== "RESOLVED" || !answer?.trim()) {
            return;
        }

        const answerNode: TreeNode = {
            id: `answer-${clarification.id}`,
            type: "ANSWER",
            label: "Resolved answer",
            data: {
                answer,
                reviewStatus: "RESOLVED",
                clarificationId: clarification.id,
            },
        };
        nodes.push(answerNode);
        connect(clarification.id, answerNode, "ANSWERED_WITH");
        resolvedAnswers.set(clarification.id, answerNode.id);
    });

    nodes.filter((node) => node.type === "DECISION").forEach((decision) => {
        const clarificationId = stringValue(decision.data, "clarificationId");
        const relation = graph.edges.find((edge) =>
            edge.target === decision.id
            && nodeById.get(edge.source)?.type === "CLARIFICATION");
        connect(
            (clarificationId && resolvedAnswers.get(clarificationId))
            ?? clarificationId
            ?? relation?.source
            ?? source?.id,
            decision,
            "DECIDED_BY",
            relation?.reason ?? null,
        );
    });

    nodes.forEach((node) => {
        if (node.type !== "SOURCE" && node.type !== "REQUIREMENT" && !parented.has(node.id)) {
            connect(source?.id, node, node.type.toLowerCase());
        }
    });

    const relationNodes: TreeNode[] = [];
    graph.edges.forEach((edge) => {
        const from = nodeById.get(edge.source);
        const to = nodeById.get(edge.target);
        if (
            from?.type !== "REQUIREMENT"
            || to?.type !== "REQUIREMENT"
            || !["DEPENDS_ON", "CONFLICTS_WITH", "SUPERSEDES"].includes(edge.relationType)
        ) {
            return;
        }

        const relationNode: TreeNode = {
            id: `relation-${edge.id}`,
            type: "RELATION",
            label: to.label,
            data: {
                relationType: edge.relationType,
                targetId: to.id,
                targetLabel: to.label,
                reason: edge.reason,
            },
        };
        relationNodes.push(relationNode);
        connect(from.id, relationNode, edge.relationType, edge.reason, `tree-${relationNode.id}`);
    });

    nodes.push(...relationNodes);
    return { projectId: graph.projectId, nodes, edges };
}

function makeFlowNodes(graph: TreeGraph): FlowNode[] {
    const children = new Map<string, string[]>();
    const childIds = new Set<string>();
    graph.edges.forEach((edge) => {
        children.set(edge.source, [...(children.get(edge.source) ?? []), edge.target]);
        childIds.add(edge.target);
    });

    const positions = new Map<string, { x: number; y: number }>();
    const visited = new Set<string>();
    const root = graph.nodes.find((node) => node.type === "SOURCE")
        ?? graph.nodes.find((node) => !childIds.has(node.id));
    const rootChildren = root
        ? children.get(root.id) ?? graph.nodes.filter((node) => node.id !== root.id).map((node) => node.id)
        : [];
    const rootRadius = Math.max(300, rootChildren.length * 270 / (2 * Math.PI));
    const branchSpacing = 240;

    function placeBranch(
        nodeId: string,
        angle: number,
        sectorWidth: number,
        depth: number,
    ) {
        if (visited.has(nodeId)) {
            return;
        }
        visited.add(nodeId);
        const radius = rootRadius + (depth - 1) * branchSpacing;
        positions.set(nodeId, {
            x: Math.cos(angle) * radius,
            y: Math.sin(angle) * radius,
        });

        const descendants = children.get(nodeId) ?? [];
        const branchWidth = sectorWidth * 0.72;
        descendants.forEach((childId, index) => {
            const childAngle = angle
                + ((index + 0.5) / descendants.length - 0.5) * branchWidth;
            placeBranch(
                childId,
                childAngle,
                branchWidth / descendants.length,
                depth + 1,
            );
        });
    }

    if (root) {
        visited.add(root.id);
        positions.set(root.id, { x: 0, y: 0 });
        rootChildren.forEach((childId, index) => {
            const angle = -Math.PI / 2 + (index * 2 * Math.PI) / rootChildren.length;
            placeBranch(childId, angle, (2 * Math.PI) / rootChildren.length, 1);
        });
    }

    const unplaced = graph.nodes.filter((node) => !visited.has(node.id));
    unplaced.forEach((node, index) => {
        const angle = -Math.PI / 2 + (index * 2 * Math.PI) / unplaced.length;
        placeBranch(node.id, angle, (2 * Math.PI) / unplaced.length, 1);
    });

    return graph.nodes.map((node) => ({
        id: node.id,
        type: flowNodeType[node.type],
        position: positions.get(node.id) ?? { x: 0, y: 0 },
        data: {
            ...node.data,
            label: node.label,
            nodeType: node.type,
        },
        draggable: true,
        sourcePosition: Position.Bottom,
        targetPosition: Position.Top,
    }));
}

function getHandlePair(
    source: { x: number; y: number },
    target: { x: number; y: number },
) {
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

function nodeStatusColor(node: TreeNode | undefined): string | null {
    if (!node) return null;
    const status = (
        stringValue(node.data, "approvalStatus")
        ?? stringValue(node.data, "reviewStatus")
        ?? stringValue(node.data, "removalReviewStatus")
        ?? stringValue(node.data, "requirementReviewStatus")
        ?? stringValue(node.data, "status")
    )?.toUpperCase();

    if (status === "APPROVED" || status === "ACCEPTED" || status === "ANSWERED" || status === "RESOLVED") {
        return "var(--color-success-text)";
    }
    if (status === "REJECTED" || status === "DISMISSED") {
        return "var(--color-danger-progress)";
    }
    if (status === "PENDING" || status === "OPEN") {
        return "var(--color-muted)";
    }
    return null;
}

type Point = { x: number; y: number };

function makeFlowEdges(
    graph: TreeGraph,
    positions: Map<string, Point>,
    selectedEdgeId: string | null,
): Edge[] {
    const nodeById = new Map(graph.nodes.map((node) => [node.id, node]));

    return graph.edges.map((edge) => {
        const selected = edge.id === selectedEdgeId;
        const targetNode = nodeById.get(edge.target);
        const statusColor = nodeStatusColor(targetNode);
        const stroke = statusColor
            ?? (edge.relationType === "CONFLICTS_WITH"
                ? "var(--color-danger-progress)"
                : edge.relationType === "CLARIFIED_BY"
                    ? "var(--color-success-text)"
                    : "var(--color-muted)");
        const sourcePosition = positions.get(edge.source) ?? { x: 0, y: 0 };
        const targetPosition = positions.get(edge.target) ?? { x: 0, y: 0 };
        const handles = getHandlePair(sourcePosition, targetPosition);

        return {
            id: edge.id,
            source: edge.source,
            target: edge.target,
            sourceHandle: handles.source,
            targetHandle: handles.target,
            type: "straight",
            label: edge.relationType.toLowerCase().replaceAll("_", " "),
            labelShowBg: true,
            labelBgStyle: {
                fill: "var(--color-surface)",
                fillOpacity: 0.98,
                stroke: "var(--color-border)",
                strokeWidth: 1,
            },
            labelBgPadding: [7, 4] as [number, number],
            labelBgBorderRadius: 4,
            markerEnd: { type: MarkerType.ArrowClosed, color: stroke },
            style: { stroke, strokeWidth: selected ? 3 : 2 },
            labelStyle: {
                fill: "var(--color-text)",
                fontSize: 12,
                fontWeight: 600,
            },
            interactionWidth: 24,
            selectable: true,
            data: { reason: edge.reason, relationType: edge.relationType },
        };
    });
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
            ? `${requirement.title}, ${requirement.status}, ${requirement.approvalStatus}`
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
    if (node.type === "SCOPE_CHANGE") {
        const change = snapshot.scopeChanges?.find((item) => item.id === node.id);
        return change
            ? `${change.changeType}, ${change.reviewStatus}: ${change.title}`
            : "Not present in this version";
    }
    return snapshot.originalRequest ?? "Source request";
}

function ProvenanceGraphPage() {
    const refreshVersion = useRefetchOnFocus();
    const [searchParams, setSearchParams] = useSearchParams();
    const projectId = searchParams.get("projectId") ?? "";
    const targetRequirementId = searchParams.get("requirementId");
    const [projects, setProjects] = useState<ProjectSummary[]>([]);
    const [projectsLoading, setProjectsLoading] = useState(true);
    const [projectError, setProjectError] = useState<string | null>(null);
    const [loadedProject, setLoadedProject] = useState<LoadedProjectData | null>(null);
    const [graphError, setGraphError] = useState<ProjectLoadError | null>(null);
    const [nodeHistory, setNodeHistory] = useState<LoadedNodeHistory | null>(null);
    const [historyError, setHistoryError] = useState<HistoryLoadError | null>(null);
    const [selectedNodeId, setSelectedNodeId] = useState<string | null>(null);
    const [selectedEdgeId, setSelectedEdgeId] = useState<string | null>(null);
    const [flowNodes, setFlowNodes, onNodesChange] = useNodesState<FlowNode>([]);
    const flowInstanceRef = useRef<ReactFlowInstance<FlowNode, Edge> | null>(null);
    const workspaceRef = useRef<HTMLDivElement>(null);
    const settleTimer = useRef<number | null>(null);

    useEffect(() => () => {
        if (settleTimer.current !== null) window.clearTimeout(settleTimer.current);
    }, []);

    useEffect(() => {
        let active = true;
        getProjects()
            .then((result) => {
                if (active) {
                    setProjects(result);
                    setProjectError(null);
                    const lastOpenedProjectId = getLastOpenedProjectId();
                    const defaultProjectId = result.some(
                        (project) => project.id === lastOpenedProjectId,
                    )
                        ? lastOpenedProjectId
                        : getMostRecentlyModifiedProjectId(result);
                    setSearchParams((current) => {
                        if (current.get("projectId") || !defaultProjectId) return current;
                        const next = new URLSearchParams(current);
                        next.set("projectId", defaultProjectId);
                        return next;
                    }, { replace: true });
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
    }, [refreshVersion, setSearchParams]);

    useEffect(() => {
        if (!projectId) {
            setLoadedProject(null);
            setGraphError(null);
            setSelectedNodeId(null);
            setSelectedEdgeId(null);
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
                setSelectedEdgeId(null);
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
    }, [projectId, refreshVersion]);

    const activeProject = loadedProject?.projectId === projectId
        ? loadedProject
        : null;
    const activeProjectId = activeProject?.projectId;
    const graph = activeProject?.graph ?? null;
    const evidence = activeProject?.evidence ?? EMPTY_EVIDENCE;
    const versions = activeProject?.versions ?? EMPTY_VERSIONS;
    const activeGraphError = graphError?.projectId === projectId
        ? graphError.message
        : null;
    const projectDataLoading = Boolean(projectId)
        && activeProject === null
        && activeGraphError === null;

    useEffect(() => {
        if (!activeProjectId) return;
        const frame = window.requestAnimationFrame(() => {
            centerWorkspaceInViewport(workspaceRef.current);
        });
        return () => window.cancelAnimationFrame(frame);
    }, [activeProjectId]);

    const treeGraph = useMemo(() => makeTreeGraph(graph), [graph]);
    const layoutNodes = useMemo(() => makeFlowNodes(treeGraph), [treeGraph]);

    useEffect(() => {
        if (!targetRequirementId) return;
        const frame = window.requestAnimationFrame(() => {
            const requirement = treeGraph.nodes.find((node) => node.type === "REQUIREMENT" && node.id === targetRequirementId);
            if (requirement) setSelectedNodeId(requirement.id);
        });
        return () => window.cancelAnimationFrame(frame);
    }, [targetRequirementId, treeGraph]);

    useEffect(() => {
        setFlowNodes(layoutNodes);
    }, [layoutNodes, setFlowNodes]);

    const displayedFlowNodes = flowNodes.length === layoutNodes.length
    && flowNodes.every((node, index) => node.id === layoutNodes[index]?.id)
        ? flowNodes
        : layoutNodes;
    // Handle sides are frozen to the layout, or to the positions that last settled,
    // so edges do not flip sides while a node is being dragged.
    const layoutPositions = useMemo(
        () => new Map<string, Point>(
            layoutNodes.map((node): [string, Point] => [node.id, node.position]),
        ),
        [layoutNodes],
    );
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
        fallbackSize: (node) => (node.data.nodeType === "SOURCE"
            ? { width: 300, height: 120 }
            : { width: 218, height: 110 }),
        onSettled: (positions) => setHandleSnapshot({ source: layoutNodes, positions }),
        resetKey: layoutNodes,
    });

    function finishNodeDrag(released: FlowNode[]) {
        dragPhysics.dragStop(released);
        const ids = new Set(released.map((node) => node.id));
        setFlowNodes((current) => current.map((node) => (
            ids.has(node.id) ? { ...node, className: "is-settling" } : node
        )));
        if (settleTimer.current !== null) window.clearTimeout(settleTimer.current);
        settleTimer.current = window.setTimeout(() => {
            settleTimer.current = null;
            setFlowNodes((current) => (
                current.some((node) => node.className === "is-settling")
                    ? current.map((node) => (
                        node.className === "is-settling" ? { ...node, className: undefined } : node
                    ))
                    : current
            ));
        }, 760);
    }

    // Every change, including keyboard moves, may leave nodes overlapping. settleSoon
    // is a no-op when nothing is overlapping, so calling it on each change is cheap.
    const handleNodesChange = useCallback<OnNodesChange<FlowNode>>(
        (changes) => {
            onNodesChange(changes);
            dragPhysics.settleSoon();
        },
        [onNodesChange, dragPhysics],
    );

    const flowEdges = useMemo(
        () => makeFlowEdges(treeGraph, handlePositions, selectedEdgeId),
        [treeGraph, handlePositions, selectedEdgeId],
    );

    useEffect(() => {
        if (layoutNodes.length === 0 || !flowInstanceRef.current) return;
        const frame = window.requestAnimationFrame(() => {
            const instance = flowInstanceRef.current;
            if (instance) centerFlowOnOriginalRequest(instance, layoutNodes);
        });
        return () => window.cancelAnimationFrame(frame);
    }, [layoutNodes]);
    const selectedNode = treeGraph.nodes.find((node) => node.id === selectedNodeId) ?? null;
    const selectedPersistedNode = selectedNode?.type === "ANSWER"
        ? graph?.nodes.find((node) =>
        node.id === stringValue(selectedNode.data, "clarificationId")) ?? null
        : selectedNode && selectedNode.type !== "RELATION"
            ? graph?.nodes.find((node) => node.id === selectedNode.id) ?? null
            : null;
    const selectedEdge = treeGraph.edges.find((edge) => edge.id === selectedEdgeId) ?? null;
    const selectedEdgeSource = selectedEdge
        ? treeGraph.nodes.find((node) => node.id === selectedEdge.source)
        : null;
    const selectedEdgeTarget = selectedEdge
        ? treeGraph.nodes.find((node) => node.id === selectedEdge.target)
        : null;
    const selectedNodeIdForHistory = selectedPersistedNode?.id ?? null;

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
    const citationEvidence = selectedNode
        ? evidence.filter((item) => {
            if (selectedNode.type === "EVIDENCE") {
                return item.id === selectedNode.id;
            }
            if (selectedNode.type === "REQUIREMENT") {
                return item.requirementId === selectedNode.id;
            }
            if (selectedNode.type === "SCOPE_CHANGE") {
                return item.scopeChangeId === selectedNode.id;
            }
            return false;
        }).sort((left, right) => {
            const leftScopeProof = left.scopeChangeId !== null
                && left.lifecycleStatus !== "PROPOSAL";
            const rightScopeProof = right.scopeChangeId !== null
                && right.lifecycleStatus !== "PROPOSAL";
            return Number(rightScopeProof) - Number(leftScopeProof);
        }).slice(0, 1)
        : [];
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
        ? treeGraph.edges.filter((edge) =>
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
        && Boolean(selectedPersistedNode)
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
                    <h1>Provenance graph</h1>
                    <p className="provenance-page__description type-lead">
                        See how persisted requirements connect to source evidence,
                        clarifications, and decisions.
                    </p>
                </div>
                <ProjectSelector
                    className="provenance-project-picker"
                    label="Project"
                    options={projects}
                    value={projectId}
                    onChange={selectProject}
                    disabled={projectsLoading || projects.length === 0}
                />
            </header>

            {projectError && (
                <div className="provenance-alert" role="alert">
                    <AlertCircle size={17} />
                    <span>{projectError}</span>
                </div>
            )}

            {projectsLoading || projectDataLoading ? (
                <div className="provenance-loading-skeleton" role="status" aria-label="Loading project graph">
                    <div className="provenance-loading-skeleton__toolbar">
                        <Skeleton width="25%" height={15} />
                        <Skeleton width="42%" height={10} />
                    </div>
                    <div className="provenance-loading-skeleton__workspace">
                        <div className="provenance-loading-skeleton__canvas">
                            <span className="provenance-loading-skeleton__spokes" />
                            <Skeleton className="provenance-loading-skeleton__source" width={190} height={72} />
                            <Skeleton className="provenance-loading-skeleton__node provenance-loading-skeleton__node--one" width={142} height={62} />
                            <Skeleton className="provenance-loading-skeleton__node provenance-loading-skeleton__node--two" width={142} height={62} />
                            <Skeleton className="provenance-loading-skeleton__node provenance-loading-skeleton__node--three" width={142} height={62} />
                        </div>
                        <aside className="provenance-loading-skeleton__inspector">
                            <Skeleton width="42%" height={14} />
                            <Skeleton width="76%" height={21} />
                            <Skeleton width="100%" height={72} />
                            <Skeleton width="65%" height={10} />
                            <Skeleton width="88%" height={10} />
                        </aside>
                    </div>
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
                            <span>
                                {treeGraph.nodes.filter((node) => node.type === "REQUIREMENT").length}
                                {" features · "}
                                {treeGraph.edges.length} branches
                            </span>
                        </div>
                        <div className="provenance-legend" aria-label="Graph legend">
                            <span><i className="legend-dot legend-dot--approved" /> Approved</span>
                            <span><i className="legend-dot legend-dot--pending" /> Pending</span>
                            <span><i className="legend-dot legend-dot--rejected" /> Rejected</span>
                        </div>
                    </div>
                    <div className="provenance-workspace" ref={workspaceRef}>
                        <section className="provenance-canvas" aria-label="Project provenance graph">
                            {treeGraph.nodes.length > 0 ? (
                                <ReactFlow
                                    nodes={displayedFlowNodes}
                                    edges={flowEdges}
                                    nodeTypes={nodeTypes}
                                    onNodesChange={handleNodesChange}
                                    onNodeDragStart={(_, node, nodes) => dragPhysics.dragStart(nodes.length > 0 ? nodes : [node])}
                                    onNodeDrag={(_, node, nodes) => dragPhysics.drag(nodes.length > 0 ? nodes : [node])}
                                    onNodeDragStop={(_, node, nodes) => finishNodeDrag(nodes.length > 0 ? nodes : [node])}
                                    onInit={(instance) => {
                                        flowInstanceRef.current = instance;
                                        requestAnimationFrame(() => {
                                            centerWorkspaceInViewport(workspaceRef.current);
                                            centerFlowOnOriginalRequest(instance, displayedFlowNodes);
                                        });
                                    }}
                                    onNodeClick={(_, node) => {
                                        setSelectedNodeId(node.id);
                                        setSelectedEdgeId(null);
                                    }}
                                    onEdgeClick={(_, edge) => {
                                        setSelectedNodeId(null);
                                        setSelectedEdgeId(edge.id);
                                    }}
                                    minZoom={0.25}
                                    maxZoom={1.5}
                                    nodesDraggable
                                    nodesConnectable={false}
                                    edgesReconnectable={false}
                                    nodesFocusable
                                    edgesFocusable
                                    elementsSelectable
                                >
                                    <Background color="var(--color-border)" gap={22} size={1} />
                                    <Controls position="bottom-left" />
                                </ReactFlow>
                            ) : (
                                <div className="provenance-state provenance-state--empty">
                                    <p>This project has no graph nodes yet.</p>
                                </div>
                            )}
                        </section>

                        <aside className="evidence-inspector" aria-label="Provenance inspector">
                            {selectedEdge ? (
                                <>
                                    <div className="inspector-heading">
                                        <span>Relationship</span>
                                        <h2>{selectedEdge.relationType.replaceAll("_", " ")}</h2>
                                    </div>
                                    <InspectorField
                                        label="From"
                                        value={selectedEdgeSource
                                            ? `${selectedEdgeSource.label} (${selectedEdgeSource.type.toLowerCase()})`
                                            : selectedEdge.source}
                                    />
                                    <InspectorField
                                        label="To"
                                        value={selectedEdgeTarget
                                            ? `${selectedEdgeTarget.label} (${selectedEdgeTarget.type.toLowerCase()})`
                                            : selectedEdge.target}
                                    />
                                    <InspectorField
                                        label="Reason"
                                        value={selectedEdge.reason}
                                    />
                                    <div className="inspector-section edge-inspector__actions">
                                        {selectedEdgeSource && (
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    setSelectedEdgeId(null);
                                                    setSelectedNodeId(selectedEdgeSource.id);
                                                }}
                                            >
                                                Inspect source node
                                            </button>
                                        )}
                                        {selectedEdgeTarget && (
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    setSelectedEdgeId(null);
                                                    setSelectedNodeId(selectedEdgeTarget.id);
                                                }}
                                            >
                                                Inspect target node
                                            </button>
                                        )}
                                    </div>
                                </>
                            ) : selectedNode ? (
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
                                            {citationEvidence.length > 0 && (
                                                <div className="inspector-section">
                                                    <h3>Source citations</h3>
                                                    <ul className="citation-list">
                                                        {citationEvidence.map((item) => (
                                                            <li key={item.id}>
                                                                <blockquote className="evidence-quote">
                                                                    {item.sourceText}
                                                                </blockquote>
                                                                <span className="evidence-offset">
                                                                    Source offsets: {item.startOffset ?? "—"}–{item.endOffset ?? "—"}
                                                                </span>
                                                            </li>
                                                        ))}
                                                    </ul>
                                                </div>
                                            )}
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
                                    {selectedNode.type === "SCOPE_CHANGE" && (
                                        <>
                                            <InspectorField
                                                label="Change type"
                                                value={stringValue(selectedNode.data, "changeType")}
                                            />
                                            <InspectorField
                                                label="Description"
                                                value={stringValue(selectedNode.data, "description")}
                                            />
                                            <InspectorField
                                                label="Review status"
                                                value={stringValue(selectedNode.data, "reviewStatus")}
                                            />
                                            <InspectorField
                                                label="Requirement review"
                                                value={stringValue(selectedNode.data, "requirementReviewStatus")}
                                            />
                                            <InspectorField
                                                label="Removal review"
                                                value={stringValue(selectedNode.data, "removalReviewStatus")}
                                            />
                                            <InspectorField
                                                label="Client request"
                                                value={stringValue(selectedNode.data, "newClientRequest")}
                                            />
                                            {citationEvidence.length > 0 && (
                                                <div className="inspector-section">
                                                    <h3>Source citations</h3>
                                                    <ul className="citation-list">
                                                        {citationEvidence.map((item) => (
                                                            <li key={item.id}>
                                                                <blockquote className="evidence-quote">
                                                                    {item.sourceText}
                                                                </blockquote>
                                                                <span className="evidence-offset">
                                                                    Source offsets: {item.startOffset ?? "—"}–{item.endOffset ?? "—"}
                                                                </span>
                                                            </li>
                                                        ))}
                                                    </ul>
                                                </div>
                                            )}
                                        </>
                                    )}
                                    {selectedNode.type === "RELATION" && (
                                        <>
                                            <InspectorField
                                                label="Relationship"
                                                value={stringValue(selectedNode.data, "relationType")
                                                    ?.replaceAll("_", " ") ?? null}
                                            />
                                            <InspectorField
                                                label="Related feature"
                                                value={stringValue(selectedNode.data, "targetLabel")}
                                            />
                                            <InspectorField
                                                label="Reason"
                                                value={stringValue(selectedNode.data, "reason")}
                                            />
                                            <div className="inspector-section edge-inspector__actions">
                                                <button
                                                    type="button"
                                                    onClick={() => {
                                                        setSelectedEdgeId(null);
                                                        setSelectedNodeId(
                                                            stringValue(selectedNode.data, "targetId"),
                                                        );
                                                    }}
                                                >
                                                    Inspect related feature
                                                </button>
                                            </div>
                                        </>
                                    )}
                                    {selectedNode.type === "ANSWER" && (
                                        <>
                                            <InspectorField
                                                label="Resolved answer"
                                                value={stringValue(selectedNode.data, "answer")}
                                            />
                                            <InspectorField
                                                label="Status"
                                                value={stringValue(selectedNode.data, "reviewStatus")}
                                            />
                                        </>
                                    )}

                                    {connectedEdges.length > 0 && (
                                        <div className="inspector-section">
                                            <h3>Provenance links</h3>
                                            <ul className="provenance-links">
                                                {connectedEdges.map((edge) => (
                                                    <li key={edge.id}>
                                                        <button
                                                            type="button"
                                                            className="provenance-link-button"
                                                            onClick={() => {
                                                                setSelectedNodeId(null);
                                                                setSelectedEdgeId(edge.id);
                                                            }}
                                                        >
                                                            {edge.relationType.replaceAll("_", " ")}
                                                        </button>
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
                                        {selectedNode.type === "RELATION" ? (
                                            <p className="inspector-muted">
                                                This relationship is shown between its source feature and related feature.
                                            </p>
                                        ) : historyLoading ? (
                                            <div className="inspector-history-skeleton" role="status" aria-label="Loading node history">
                                                <Skeleton width="48%" height={11} />
                                                <Skeleton width="82%" height={9} />
                                                <Skeleton width="68%" height={9} />
                                            </div>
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
                                                                {selectedPersistedNode && (
                                                                    <span>{describeVersion(selectedPersistedNode, version)}</span>
                                                                )}
                                                                <time dateTime={apiDateTimeValue(version.createdAt)}>
                                                                    {formatIstDateTime(version.createdAt)}
                                                                </time>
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
                                    <p>Select a node or relationship to inspect its details, citations, and version history.</p>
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
