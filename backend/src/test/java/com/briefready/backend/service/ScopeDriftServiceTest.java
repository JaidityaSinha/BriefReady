package com.briefready.backend.service;

import com.briefready.backend.dto.request.AiScopeDriftRequestDTO;
import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.dto.response.ScopeDriftResponseDTO;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.exception.InvalidAiResponseException;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ScopeDriftServiceTest {

    @Test
    void sendsOnlyApprovedRequirementsAndPersistsValidatedChanges() {
        UUID projectId = UUID.randomUUID();
        UUID approvedId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Website")
                .originalRequest("Build a website")
                .build();
        Requirement approved = requirement(
                project, approvedId, ApprovalStatus.APPROVED);
        Requirement pending = requirement(
                project, UUID.randomUUID(), ApprovalStatus.PENDING);

        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        AiServiceClient aiClient = mock(AiServiceClient.class);
        ScopeChangePersistenceService persistence =
                mock(ScopeChangePersistenceService.class);
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId))
                .thenReturn(List.of(approved, pending));

        ScopeDriftChangeDTO aiChange = ScopeDriftChangeDTO.builder()
                .tempId("SD1")
                .title("Dashboard")
                .changeType("MODIFIED")
                .confidence(0.9)
                .description("Add analytics.")
                .affectedRequirementIds(List.of(approvedId.toString()))
                .impact("HIGH")
                .reason("The request expands the existing site.")
                .evidence(List.of(EvidenceDTO.builder()
                        .text("Add analytics.")
                        .startOffset(0)
                        .endOffset(14)
                        .build()))
                .build();
        when(aiClient.analyzeScopeDrift(any()))
                .thenReturn(new ScopeDriftResponseDTO(List.of(aiChange)));
        ScopeChangeResponseDTO persisted = ScopeChangeResponseDTO.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .changeType(ScopeChangeType.MODIFIED)
                .title("Dashboard")
                .impact(ScopeImpact.HIGH)
                .reviewStatus(ScopeChangeReviewStatus.PENDING)
                .build();
        when(persistence.persistPendingChanges(
                eq(projectId), anyString(), anyList(), anyMap()))
                .thenReturn(List.of(persisted));

        ScopeDriftService service = new ScopeDriftService(
                projects, requirements, mock(ClarificationRepository.class),
                mock(DecisionRepository.class), aiClient,
                new ScopeDriftIntegrityService(), persistence, "");

        var result = service.analyze(projectId, "Add analytics.");

        ArgumentCaptor<AiScopeDriftRequestDTO> requestCaptor =
                ArgumentCaptor.forClass(AiScopeDriftRequestDTO.class);
        verify(aiClient).analyzeScopeDrift(requestCaptor.capture());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> briefRequirements =
                (List<Map<String, Object>>) requestCaptor.getValue()
                        .getApprovedBrief().get("requirements");
        assertEquals(1, briefRequirements.size());
        assertEquals(approvedId.toString(), briefRequirements.get(0).get("id"));
        assertFalse(requestCaptor.getValue().getApprovedBrief()
                .containsKey("originalRequest"));
        assertEquals("PENDING", persisted.getReviewStatus().name());
        assertEquals(projectId, result.getProjectId());
        verify(persistence).persistPendingChanges(
                projectId, "Add analytics.", List.of(aiChange),
                Map.of(approvedId, approved));
    }

    @Test
    void rejectsUnknownAiRequirementIdsBeforePersistence() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Website")
                .originalRequest("Build a website")
                .build();
        Requirement approved = requirement(
                project, UUID.randomUUID(), ApprovalStatus.APPROVED);
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        AiServiceClient aiClient = mock(AiServiceClient.class);
        ScopeChangePersistenceService persistence =
                mock(ScopeChangePersistenceService.class);
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId)).thenReturn(List.of(approved));
        when(aiClient.analyzeScopeDrift(any())).thenReturn(
                new ScopeDriftResponseDTO(List.of(ScopeDriftChangeDTO.builder()
                        .tempId("SD1")
                        .title("Change")
                        .changeType("MODIFIED")
                        .confidence(0.8)
                        .description("Change it.")
                        .affectedRequirementIds(List.of(UUID.randomUUID().toString()))
                        .impact("LOW")
                        .reason("AI explanation.")
                        .build())));
        ScopeDriftService service = new ScopeDriftService(
                projects, requirements, mock(ClarificationRepository.class),
                mock(DecisionRepository.class), aiClient,
                new ScopeDriftIntegrityService(), persistence, "");

        assertThrows(InvalidAiResponseException.class,
                () -> service.analyze(projectId, "Change it."));
        verifyNoInteractions(persistence);
    }

    @Test
    void usesLastApprovedContentWhenARequirementHasAPendingDraft() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Website")
                .originalRequest("Build a website")
                .build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Unapproved dashboard draft")
                .description("Not yet accepted.")
                .approvedTitle("Public website")
                .approvedDescription("Approved original scope.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.PENDING)
                .active(true)
                .build();
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        AiServiceClient aiClient = mock(AiServiceClient.class);
        ScopeChangePersistenceService persistence =
                mock(ScopeChangePersistenceService.class);
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId))
                .thenReturn(List.of(requirement));
        when(aiClient.analyzeScopeDrift(any())).thenReturn(
                new ScopeDriftResponseDTO(List.of()));
        when(persistence.persistPendingChanges(
                eq(projectId), anyString(), anyList(), anyMap()))
                .thenReturn(List.of());
        ScopeDriftService service = new ScopeDriftService(
                projects, requirements, mock(ClarificationRepository.class),
                mock(DecisionRepository.class), aiClient,
                new ScopeDriftIntegrityService(), persistence, "");

        service.analyze(projectId, "No new changes.");

        ArgumentCaptor<AiScopeDriftRequestDTO> request =
                ArgumentCaptor.forClass(AiScopeDriftRequestDTO.class);
        verify(aiClient).analyzeScopeDrift(request.capture());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> baseline =
                (List<Map<String, Object>>) request.getValue()
                        .getApprovedBrief().get("requirements");
        assertEquals(1, baseline.size());
        assertEquals("Public website", baseline.get(0).get("title"));
        assertEquals("Approved original scope.",
                baseline.get(0).get("description"));
        assertEquals(ApprovalStatus.APPROVED,
                baseline.get(0).get("approvalStatus"));
    }

    @Test
    void calibratedThresholdPreservesAiSuggestionAndRequestsHumanClarification() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Store").build();
        Requirement requirement = requirement(project, requirementId, ApprovalStatus.APPROVED);
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        AiServiceClient aiClient = mock(AiServiceClient.class);
        ScopeChangePersistenceService persistence = mock(ScopeChangePersistenceService.class);
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId)).thenReturn(List.of(requirement));
        ScopeDriftChangeDTO change = ScopeDriftChangeDTO.builder()
                .tempId("SD1").title("Payment provider").changeType("MODIFIED")
                .confidence(0.42).description("Replace provider.")
                .affectedRequirementIds(List.of(requirementId.toString()))
                .impact("MEDIUM").reason("A replacement was requested.")
                .evidence(List.of(EvidenceDTO.builder().text("Replace it.").build()))
                .build();
        when(aiClient.analyzeScopeDrift(any()))
                .thenReturn(new ScopeDriftResponseDTO(List.of(change)));
        when(persistence.persistPendingChanges(eq(projectId), anyString(), anyList(), anyMap()))
                .thenReturn(List.of());

        new ScopeDriftService(projects, requirements, mock(ClarificationRepository.class),
                mock(DecisionRepository.class), aiClient, new ScopeDriftIntegrityService(),
                persistence, "0.6").analyze(projectId, "Replace it.");

        assertEquals("NEEDS_CLARIFICATION", change.getChangeType());
        assertEquals("MODIFIED", change.getAiSuggestedType());
        verify(persistence).persistPendingChanges(eq(projectId), anyString(),
                argThat(changes -> changes.getFirst().getChangeType().equals("NEEDS_CLARIFICATION")), anyMap());
    }

    private Requirement requirement(
            Project project, UUID id, ApprovalStatus approvalStatus) {
        return Requirement.builder()
                .id(id)
                .project(project)
                .title("Website")
                .description("Public pages")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(approvalStatus)
                .build();
    }
}
