import axios from "axios";
import api from "./apiClient";
import type {
    BriefVersionResponse,
    BriefVersionSummary,
    AdversarialGraph,
    AdversarialRun,
    AdversarialFinding,
    ClarificationResponse,
    EvidenceResponse,
    PersistedAnalysisResponse,
    ProjectDashboardItem,
    ProjectGraphResponse,
    ProjectSummary,
    RequirementResponse,
    ScopeChangeResponse,
    ScopeDriftAnalysisResponse,
    TeamMember, TeamInvitation, ReceivedTeamInvitation, InvitationActionResult,
    CreatedInvitation, TeamAuditEntry, ProjectRole,
} from "../types/api";

export async function getTeamMembers(projectId: string): Promise<TeamMember[]> { return (await api.get<TeamMember[]>(`/projects/${projectId}/team/members`)).data; }
export async function getTeamInvitations(projectId: string): Promise<TeamInvitation[]> { return (await api.get<TeamInvitation[]>(`/projects/${projectId}/team/invitations`)).data; }
export async function getReceivedTeamInvitations(): Promise<ReceivedTeamInvitation[]> { return (await api.get<ReceivedTeamInvitation[]>("/team/invitations/received")).data; }
export async function getTeamAudit(projectId: string): Promise<TeamAuditEntry[]> { return (await api.get<TeamAuditEntry[]>(`/projects/${projectId}/team/audit`)).data; }
export async function inviteTeamMember(projectId: string, email: string, role: ProjectRole): Promise<CreatedInvitation> { return (await api.post<CreatedInvitation>(`/projects/${projectId}/team/invitations`, { email, role })).data; }
function dispatchTeamChanged() {
    window.dispatchEvent(new Event("briefready:team-changed"));
}

export async function updateTeamRole(projectId: string, userId: string, role: ProjectRole): Promise<TeamMember> {
    const member = (await api.put<TeamMember>(`/projects/${projectId}/team/members/${userId}/role`, { role })).data;
    dispatchTeamChanged();
    return member;
}
export async function removeTeamMember(projectId: string, userId: string): Promise<void> {
    await api.delete(`/projects/${projectId}/team/members/${userId}`);
    dispatchTeamChanged();
}
export async function leaveProject(projectId: string): Promise<void> {
    await api.post(`/projects/${projectId}/team/leave`);
    dispatchTeamChanged();
}
export async function revokeTeamInvitation(projectId: string, invitationId: string): Promise<void> { await api.post(`/projects/${projectId}/team/invitations/${invitationId}/revoke`); }
export async function resendTeamInvitation(projectId: string, invitationId: string): Promise<CreatedInvitation> { return (await api.post<CreatedInvitation>(`/projects/${projectId}/team/invitations/${invitationId}/resend`)).data; }
export async function acceptReceivedTeamInvitation(invitationId: string): Promise<InvitationActionResult> {
    const result = (await api.post<InvitationActionResult>(`/team/invitations/${invitationId}/accept`)).data;
    if (result.successful) dispatchTeamChanged();
    return result;
}
export async function rejectReceivedTeamInvitation(invitationId: string): Promise<InvitationActionResult> { return (await api.post<InvitationActionResult>(`/team/invitations/${invitationId}/reject`)).data; }
export async function inviteOwnershipTransfer(projectId: string, userId: string): Promise<{id:string;recipientUserId:string;expiresAt:string;acceptanceUrl:string}> { return (await api.post(`/projects/${projectId}/team/ownership-transfers`, { userId })).data; }
export async function acceptTeamToken(kind: "invite" | "ownership", token: string): Promise<{accepted:boolean;message:string;projectId:string|null}> {
    const endpoint = kind === "invite" ? "/team/invitations/accept" : "/team/ownership-transfers/accept";
    const result = (await api.post<{accepted:boolean;message:string;projectId:string|null}>(endpoint, { token })).data;
    if (result.accepted) dispatchTeamChanged();
    return result;
}
export async function startAdversarialRun(projectId:string):Promise<AdversarialRun>{return (await api.post<AdversarialRun>(`/projects/${projectId}/adversarial/runs`)).data;}
export async function retryAdversarialAnalyst(projectId:string,runId:string,analyst:string):Promise<void>{await api.post(`/projects/${projectId}/adversarial/runs/${runId}/analysts/${analyst}/retry`);}
export async function reviewAdversarialFinding(projectId:string,runId:string,findingId:string,status:"ACCEPTED"|"REJECTED"|"ADDRESSED",explanation?:string,responseOnly=false):Promise<AdversarialFinding>{return (await api.post<AdversarialFinding>(`/projects/${projectId}/adversarial/runs/${runId}/findings/${findingId}/review`,{status,explanation,responseOnly})).data;}
export async function resolveAdversarialFindings(projectId:string,runId:string,resolutions:Array<{findingId:string;resolution:string}>):Promise<AdversarialFinding[]>{return (await api.post<AdversarialFinding[]>(`/projects/${projectId}/adversarial/runs/${runId}/resolutions`,{resolutions})).data;}

export async function getAdversarialRuns(projectId: string): Promise<AdversarialRun[]> {
    const response = await api.get<AdversarialRun[]>(`/projects/${projectId}/adversarial/runs`);
    return response.data;
}

export async function getAdversarialGraph(projectId: string, runId: string): Promise<AdversarialGraph> {
    const response = await api.get<AdversarialGraph>(`/projects/${projectId}/adversarial/runs/${runId}/graph`);
    return response.data;
}

export async function getProjects(): Promise<ProjectSummary[]> {
    const response = await api.get<ProjectSummary[]>("/projects");
    return response.data;
}

export async function getProjectDashboard(): Promise<ProjectDashboardItem[]> {
    const response = await api.get<ProjectDashboardItem[]>("/projects/dashboard");
    return response.data;
}

export async function createAnalysis(
    projectRequest: string,
): Promise<PersistedAnalysisResponse> {
    const response = await api.post<PersistedAnalysisResponse>("/analysis", {
        projectRequest,
    });
    return response.data;
}

export async function getProject(
    projectId: string,
): Promise<ProjectSummary> {
    const response = await api.get<ProjectSummary>(`/projects/${projectId}`);
    return response.data;
}

export async function deleteProject(projectId: string): Promise<void> {
    await api.delete(`/projects/${projectId}`);
    window.dispatchEvent(new Event("briefready:projects-changed"));
}

export async function getProjectRequirements(
    projectId: string,
): Promise<RequirementResponse[]> {
    const response = await api.get<RequirementResponse[]>(
        `/projects/${projectId}/requirements`,
    );
    return response.data;
}

export async function getProjectClarifications(
    projectId: string,
): Promise<ClarificationResponse[]> {
    const response = await api.get<ClarificationResponse[]>(
        `/projects/${projectId}/clarifications`,
    );
    return response.data;
}

export async function createRequirement(
    projectId: string,
    title: string,
    description: string,
): Promise<RequirementResponse> {
    const response = await api.post<RequirementResponse>(
        `/projects/${projectId}/requirements`,
        { title, description },
    );
    return response.data;
}

export async function updateRequirement(
    projectId: string,
    requirementId: string,
    title: string,
    description: string,
    expectedVersionNumber: number,
): Promise<RequirementResponse> {
    const response = await api.put<RequirementResponse>(
        `/projects/${projectId}/requirements/${requirementId}`,
        { title, description, expectedVersionNumber },
    );
    return response.data;
}

export async function reviewRequirement(
    projectId: string,
    requirementId: string,
    decision: "approve" | "reject",
): Promise<RequirementResponse> {
    const response = await api.post<RequirementResponse>(
        `/projects/${projectId}/requirements/${requirementId}/${decision}`,
    );
    return response.data;
}

export async function deleteRequirement(
    projectId: string,
    requirementId: string,
): Promise<void> {
    await api.delete(`/projects/${projectId}/requirements/${requirementId}`);
}

export async function answerClarification(
    projectId: string,
    clarificationId: string,
    answer: string,
    expectedVersionNumber: number,
): Promise<ClarificationResponse> {
    const response = await api.put<ClarificationResponse>(
        `/projects/${projectId}/clarifications/${clarificationId}/answer`,
        { answer, expectedVersionNumber },
    );
    return response.data;
}

export async function resolveClarification(
    projectId: string,
    clarificationId: string,
): Promise<ClarificationResponse> {
    const response = await api.post<ClarificationResponse>(
        `/projects/${projectId}/clarifications/${clarificationId}/resolve`,
    );
    return response.data;
}

export async function getProjectGraph(
    projectId: string,
): Promise<ProjectGraphResponse> {
    const response = await api.get<ProjectGraphResponse>(
        `/projects/${projectId}/graph`,
    );
    return response.data;
}

export async function getProjectEvidence(
    projectId: string,
): Promise<EvidenceResponse[]> {
    const response = await api.get<EvidenceResponse[]>(
        `/projects/${projectId}/evidence`,
    );
    return response.data;
}

export async function getProjectVersions(
    projectId: string,
): Promise<BriefVersionSummary[]> {
    const response = await api.get<BriefVersionSummary[]>(
        `/projects/${projectId}/versions`,
    );
    return response.data;
}

export async function getProjectVersion(
    projectId: string,
    versionNumber: number,
): Promise<BriefVersionResponse> {
    const response = await api.get<BriefVersionResponse>(
        `/projects/${projectId}/versions/${versionNumber}`,
    );
    return response.data;
}

export async function analyzeScopeDrift(
    projectId: string,
    newClientRequest: string,
): Promise<ScopeDriftAnalysisResponse> {
    const response = await api.post<ScopeDriftAnalysisResponse>(
        `/projects/${projectId}/scope-drift/analyze`,
        { newClientRequest },
    );
    return response.data;
}

export async function getProjectScopeChanges(
    projectId: string,
): Promise<ScopeChangeResponse[]> {
    const response = await api.get<ScopeChangeResponse[]>(
        `/projects/${projectId}/scope-drift/changes`,
    );
    return response.data;
}

export async function reviewScopeChange(
    projectId: string,
    changeId: string,
    decision: "accept" | "reject",
    confirmed = false,
): Promise<ScopeChangeResponse> {
    const response = await api.post<ScopeChangeResponse>(
        `/projects/${projectId}/scope-drift/changes/${changeId}/${decision}`,
        decision === "accept" ? { confirmed } : undefined,
    );
    return response.data;
}

export async function reviewRemovalProposal(
    projectId: string,
    changeId: string,
    decision: "approve" | "reject",
): Promise<ScopeChangeResponse> {
    const response = await api.post<ScopeChangeResponse>(
        `/projects/${projectId}/scope-drift/changes/${changeId}/removal-${decision}`,
    );
    return response.data;
}

export function getApiErrorMessage(
    error: unknown,
    fallbackMessage = "The project data could not be loaded. Check the backend connection and try again.",
): string {
    if (axios.isAxiosError<{ message?: string }>(error)) {
        return error.response?.data?.message
            ?? fallbackMessage;
    }
    return error instanceof Error
        ? error.message
        : fallbackMessage;
}
