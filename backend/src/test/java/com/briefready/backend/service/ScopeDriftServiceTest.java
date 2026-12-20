package com.briefready.backend.service;

import com.briefready.backend.dto.request.AiScopeDriftRequestDTO;
import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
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
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId))
                .thenReturn(List.of(approved, pending));

        ScopeDriftChangeDTO aiChange = ScopeDriftChangeDTO.builder()
                .tempId("SD1")
                .title("Dashboard")
                .changeType("MODIFIED")
                .description("Add analytics.")
                .affectedRequirementIds(List.of(approvedId.toString()))
                .impact("HIGH")
                .reason("The request expands the existing site.")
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
                new ScopeDriftIntegrityService(), persistence);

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
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId)).thenReturn(List.of(approved));
        when(aiClient.analyzeScopeDrift(any())).thenReturn(
                new ScopeDriftResponseDTO(List.of(ScopeDriftChangeDTO.builder()
                        .tempId("SD1")
                        .title("Change")
                        .changeType("MODIFIED")
                        .description("Change it.")
                        .affectedRequirementIds(List.of(UUID.randomUUID().toString()))
                        .impact("LOW")
                        .reason("AI explanation.")
                        .build())));
        ScopeDriftService service = new ScopeDriftService(
                projects, requirements, mock(ClarificationRepository.class),
                mock(DecisionRepository.class), aiClient,
                new ScopeDriftIntegrityService(), persistence);

        assertThrows(InvalidAiResponseException.class,
                () -> service.analyze(projectId, "Change it."));
        verifyNoInteractions(persistence);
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
