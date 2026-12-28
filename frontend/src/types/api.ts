export interface ProjectSummary {
    id: string;
    name: string;
    originalRequest: string;
    createdAt: string;
    updatedAt: string;
}

export type AdversarialAnalystStatus = "PENDING" | "RUNNING" | "COMPLETED" | "FAILED";
export type AdversarialRunStatus = "PENDING" | "RUNNING" | "COMPLETED" | "PARTIALLY_COMPLETED" | "FAILED";
export type AdversarialReviewStatus = "PENDING" | "ACCEPTED" | "REJECTED" | "ADDRESSED";
export interface AdversarialAnalystExecution {
    analyst: string;
    status: AdversarialAnalystStatus;
    attempts: number;
    failureMessage: string | null;
    retryHistory: string;
    startedAt: string | null;
    completedAt: string | null;
}
export interface AdversarialFinding {
    id: string;
    runId: string;
    analyst: string;
    analysts: string[];
    title: string;
    failureScenario: string;
    affectedRequirementIds: string[];
    severity: "LOW" | "MEDIUM" | "HIGH";
    likelihood: "LOW" | "MEDIUM" | "HIGH";
    confidence: number;
    priority: "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";
    riskBasis: string;
    assumptions: string[];
    openQuestions: string[];
    suggestedMitigation: string;
    reviewStatus: AdversarialReviewStatus;
    resolution: string | null;
    createdAt: string;
    resolutionBriefVersionId: string | null;
    resolutionActorUserId: string | null;
    resolutionAt: string | null;
}
export interface AdversarialRun {
    id: string;
    projectId: string;
    status: AdversarialRunStatus;
    contentHash: string;
    createdAt: string;
    startedAt: string | null;
    completedAt: string | null;
    failureMessage: string | null;
    stale: boolean;
    staleReason: string | null;
    staleAt: string | null;
    analysts: AdversarialAnalystExecution[];
    findings: AdversarialFinding[];
}

export type ProjectRole = "OWNER" | "PROJECT_MANAGER" | "DEVELOPER" | "VIEWER";
export interface TeamMember { userId: string; email: string; displayName: string; role: ProjectRole; joinedAt: string; }
export type InvitationStatus = "PENDING" | "ACCEPTED" | "REJECTED" | "EXPIRED" | "REVOKED";
export interface TeamInvitation { id: string; email: string; role: ProjectRole; status: InvitationStatus; expiresAt: string; createdAt: string; invitedBy: string; }
export interface ReceivedTeamInvitation { id: string; projectId: string; projectName: string; invitedBy: string; role: ProjectRole; status: InvitationStatus; createdAt: string; expiresAt: string; }
export interface InvitationActionResult { successful: boolean; message: string; projectId: string; }
export interface CreatedInvitation { id: string; email: string; role: ProjectRole; status: InvitationStatus; expiresAt: string; }
export interface TeamAuditEntry { id: string; eventType: string; actor: string; subject: string; previousRole: ProjectRole | null; nextRole: ProjectRole | null; details: string; createdAt: string; }
export interface AdversarialGraphNode {
    id: string;
    type: "RUN" | "REQUIREMENT" | "ANALYST" | "FINDING" | "MITIGATION"
        | "DECISION" | "REVIEWER" | "HUMAN_RESPONSE" | "BRIEF_VERSION" | "BRIEF_PATCH";
    label: string;
    data: Record<string, unknown>;
}
export interface AdversarialGraphEdge {
    id: string;
    source: string;
    target: string;
    relationshipType: string;
    reason: string | null;
}
export interface AdversarialGraph {
    projectId: string;
    runId: string;
    nodes: AdversarialGraphNode[];
    edges: AdversarialGraphEdge[];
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
    approvedTitle: string | null;
    approvedDescription: string | null;
    active: boolean;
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
    | "DECISION"
    | "SCOPE_CHANGE";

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
    scopeChangeId: string | null;
    lifecycleStatus: "PROPOSAL" | "PENDING_REQUIREMENT_REVIEW" | "ACTIVE";
    sourceText: string;
    startOffset: number | null;
    endOffset: number | null;
    createdAt: string;
}

export interface BriefVersionSummary {
    id: string;
    versionNumber: number;
    patchVersion?: number;
    versionLabel: string;
    changeSummary: string | null;
    createdAt: string;
}

export interface SnapshotEvidence {
    id: string;
    sourceText: string;
    startOffset: number | null;
    endOffset: number | null;
    requirementId?: string | null;
    scopeChangeId?: string | null;
    lifecycleStatus?: "PROPOSAL" | "PENDING_REQUIREMENT_REVIEW" | "ACTIVE";
}

export interface SnapshotRequirement {
    id: string;
    title: string;
    description: string | null;
    status: string;
    approvalStatus: string;
    active?: boolean;
    approvedTitle?: string | null;
    approvedDescription?: string | null;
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
    versionNumber?: number;
    majorVersion?: number;
    minorVersion?: number;
    patchVersion?: number;
    versionLabel?: string;
    projectName?: string;
    projectOverview?: string;
    originalRequest?: string;
    requirements?: SnapshotRequirement[];
    clarifications?: SnapshotClarification[];
    decisions?: SnapshotDecision[];
    conflicts?: Array<string | { description?: string }>;
    suggestedDeliverables?: SnapshotDeliverable[];
    adversarialPatch?: unknown;
    scopeChanges?: Array<{
        id: string;
        changeType: ScopeChangeType;
        title: string;
        description: string;
        originalText: string | null;
        proposedText: string | null;
        newClientRequest: string;
        reason: string;
        reviewStatus: ScopeChangeReviewStatus;
        requirementReviewStatus: "PENDING" | "APPROVED" | "REJECTED" | null;
        removalReviewStatus: "PENDING" | "APPROVED" | "REJECTED" | null;
        resultingRequirementId: string | null;
        evidence: SnapshotEvidence[];
    }>;
}

export interface BriefVersionResponse {
    id: string;
    projectId: string;
    versionNumber: number;
    patchVersion?: number;
    versionLabel: string;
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
export type ScopeRemovalReviewStatus = "PENDING" | "APPROVED" | "REJECTED";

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
    resultingRequirementId: string | null;
    removalReviewStatus: ScopeRemovalReviewStatus | null;
    requirementReviewStatus: "PENDING" | "APPROVED" | "REJECTED" | null;
    evidence: EvidenceResponse[];
    createdAt: string;
    reviewedAt: string | null;
    removalReviewedAt: string | null;
}

export interface ScopeDriftAnalysisResponse {
    projectId: string;
    changes: ScopeChangeResponse[];
}
