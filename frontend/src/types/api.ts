export interface ProjectSummary {
    id: string;
    name: string;
    originalRequest: string;
    createdAt: string;
    updatedAt: string;
}

export type GraphNodeType =
    | "SOURCE"
    | "REQUIREMENT"
    | "EVIDENCE"
    | "CLARIFICATION"
    | "DECISION";

export interface GraphNodeResponse {
    id: string;
    type: GraphNodeType;
    label: string;
    data: Record<string, unknown>;
}

export interface GraphEdgeResponse {
    id: string;
    source: string;
    target: string;
    relationType: string;
    reason: string | null;
}

export interface ProjectGraphResponse {
    projectId: string;
    nodes: GraphNodeResponse[];
    edges: GraphEdgeResponse[];
}

export interface EvidenceResponse {
    id: string;
    projectId: string;
    requirementId: string | null;
    sourceText: string;
    startOffset: number | null;
    endOffset: number | null;
    createdAt: string;
}

export interface BriefVersionSummary {
    id: string;
    versionNumber: number;
    changeSummary: string | null;
    createdAt: string;
}

export interface SnapshotEvidence {
    id: string;
    sourceText: string;
    startOffset: number | null;
    endOffset: number | null;
}

export interface SnapshotRequirement {
    id: string;
    title: string;
    description: string | null;
    status: string;
    approvalStatus: string;
    evidence: SnapshotEvidence[];
}

export interface SnapshotClarification {
    id: string;
    question: string;
    answer: string | null;
    status: string;
}

export interface SnapshotDecision {
    id: string;
    decisionText: string;
    approvalStatus: string;
}

export interface BriefSnapshot {
    requirements?: SnapshotRequirement[];
    clarifications?: SnapshotClarification[];
    decisions?: SnapshotDecision[];
}

export interface BriefVersionResponse {
    id: string;
    projectId: string;
    versionNumber: number;
    snapshot: BriefSnapshot;
    changeSummary: string | null;
    createdAt: string;
}

export type ScopeChangeType =
    | "NEW"
    | "MODIFIED"
    | "CONFLICTING"
    | "REMOVED";

export type ScopeImpact = "LOW" | "MEDIUM" | "HIGH";
export type ScopeChangeReviewStatus = "PENDING" | "ACCEPTED" | "REJECTED";

export interface ScopeChangeResponse {
    id: string;
    projectId: string;
    changeType: ScopeChangeType;
    title: string;
    description: string;
    affectedRequirementIds: string[];
    impact: ScopeImpact;
    originalText: string | null;
    proposedText: string | null;
    newClientRequest: string;
    reason: string;
    reviewStatus: ScopeChangeReviewStatus;
    createdAt: string;
    reviewedAt: string | null;
}

export interface ScopeDriftAnalysisResponse {
    projectId: string;
    changes: ScopeChangeResponse[];
}
