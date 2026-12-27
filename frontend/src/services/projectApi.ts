import axios from "axios";
import api from "./apiClient";
import type {
    BriefVersionResponse,
    BriefVersionSummary,
    AdversarialGraph,
    AdversarialRun,
    ClarificationResponse,
    EvidenceResponse,
    PersistedAnalysisResponse,
    ProjectDashboardItem,
    ProjectGraphResponse,
    ProjectSummary,
    RequirementResponse,
    ScopeChangeResponse,
    ScopeDriftAnalysisResponse,
} from "../types/api";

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
): Promise<RequirementResponse> {
    const response = await api.put<RequirementResponse>(
        `/projects/${projectId}/requirements/${requirementId}`,
        { title, description },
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
): Promise<ClarificationResponse> {
    const response = await api.put<ClarificationResponse>(
        `/projects/${projectId}/clarifications/${clarificationId}/answer`,
        { answer },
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
