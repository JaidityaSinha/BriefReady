export interface ProjectSummary {
    id: string;
    name: string;
    originalRequest: string;
    createdAt: string;
    updatedAt: string;
}

export interface ProjectDashboardItem {
    id: string;
    name: string;
    updatedAt: string;
    requirementCount: number;
    pendingApprovalCount: number;
    openClarificationCount: number;
    pendingScopeChangeCount: number;
}

export interface AnalysisEvidence {
    tempId: string;
    text: string;
    startOffset: number;
    endOffset: number;
}

export interface AnalysisRequirement {
    tempId: string;
    title: string;
    description: string;
    classification: "EXPLICIT" | "INFERRED" | "UNCLEAR";
    evidence: AnalysisEvidence[];
    confidence: number;
}

export interface AnalysisClarification {
    tempId: string;
    phrase: string;
    issue: string;
    question: string;
}

export interface AnalysisMissingDecision {
    tempId: string;
    topic: string;
    question: string;
}

export interface AnalysisConflict {
    tempId: string;
    description: string;
    firstStatement: string;
    secondStatement: string;
    question: string;
}

export interface AnalysisDeliverable {
    tempId: string;
    title: string;
    description: string;
    basedOn: string[];
}

export interface AnalysisResponse {
    projectOverview: string;
    requirements: AnalysisRequirement[];
    ambiguities: AnalysisClarification[];
    missingDecisions: AnalysisMissingDecision[];
    conflicts: AnalysisConflict[];
    suggestedDeliverables: AnalysisDeliverable[];
    suggestedRelationships: Array<{
        sourceTempId: string;
        targetTempId: string;
        type: string;
        reason: string;
    }>;
}

export interface PersistedAnalysisResponse {
    projectId: string;
    analysis: AnalysisResponse;
}

export interface RequirementResponse {
    id: string;
    projectId: string;
    title: string;
    description: string | null;
    status: string;
    approvalStatus: "PENDING" | "APPROVED" | "REJECTED";
    sourceText: string | null;
    createdAt: string;
}

export interface ClarificationResponse {
    id: string;
    projectId: string;
    requirementId: string | null;
    question: string;
    answer: string | null;
    status: "OPEN" | "ANSWERED" | "RESOLVED" | "DISMISSED";
    context: string | null;
    createdAt: string;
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

export interface SnapshotDeliverable {
    tempId: string;
    title: string;
    description: string;
    basedOn: string[];
}

export interface BriefSnapshot {
    projectName?: string;
    projectOverview?: string;
    originalRequest?: string;
    requirements?: SnapshotRequirement[];
    clarifications?: SnapshotClarification[];
    decisions?: SnapshotDecision[];
    conflicts?: Array<string | { description?: string }>;
    suggestedDeliverables?: SnapshotDeliverable[];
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
