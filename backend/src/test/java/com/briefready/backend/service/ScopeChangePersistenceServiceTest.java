package com.briefready.backend.service;

import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.ScopeChange;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.ScopeChangeRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class ScopeChangePersistenceServiceTest {

    @Test
    void persistsChangeAsPendingWithApprovedTextAndExactClientRequest() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Website")
                .build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Public site")
                .description("A responsive website.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.APPROVED)
                .build();

        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        AtomicReference<ScopeChange> savedRecord = new AtomicReference<>();
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(changes.saveAll(anyList())).thenAnswer(invocation -> {
            List<ScopeChange> records = invocation.getArgument(0);
            records.forEach(record -> {
                record.setId(UUID.randomUUID());
                record.setCreatedAt(LocalDateTime.now());
            });
            savedRecord.set(records.get(0));
            return records;
        });

        ScopeChangePersistenceService service =
                new ScopeChangePersistenceService(
                        projects, changes, new ObjectMapper());
        ScopeDriftChangeDTO aiChange = ScopeDriftChangeDTO.builder()
                .tempId("SD1")
                .title("Analytics")
                .changeType("MODIFIED")
                .description("Add analytics.")
                .affectedRequirementIds(List.of(requirementId.toString()))
                .impact("HIGH")
                .reason("The request expands the site.")
                .build();

        var result = service.persistPendingChanges(
                projectId,
                "Add a private analytics dashboard.",
                List.of(aiChange),
                Map.of(requirementId, requirement));

        verify(changes).saveAll(anyList());
        ScopeChange persisted = savedRecord.get();
        assertEquals(ScopeChangeReviewStatus.PENDING,
                persisted.getReviewStatus());
        assertEquals("[\"" + requirementId + "\"]",
                persisted.getAffectedRequirementIds());
        assertEquals("Public site\nA responsive website.",
                persisted.getOriginalText());
        assertEquals("Analytics\nAdd analytics.", persisted.getProposedText());
        assertEquals("Add a private analytics dashboard.",
                persisted.getNewClientRequest());
        assertEquals(requirementId,
                result.get(0).getAffectedRequirementIds().get(0));
        assertEquals(ScopeChangeReviewStatus.PENDING,
                result.get(0).getReviewStatus());
    }

    @Test
    void reviewRecordsDecisionAndPreventsSecondReview() {
        UUID projectId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        ScopeChange change = ScopeChange.builder()
                .id(changeId)
                .project(Project.builder().id(projectId).build())
                .changeType(com.briefready.backend.enums.ScopeChangeType.NEW)
                .title("Dashboard")
                .description("Add a dashboard.")
                .affectedRequirementIds("[]")
                .impact(com.briefready.backend.enums.ScopeImpact.LOW)
                .newClientRequest("Add a dashboard.")
                .reason("Not in the approved brief.")
                .reviewStatus(ScopeChangeReviewStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        when(changes.findByIdAndProjectId(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        ScopeChangePersistenceService service =
                new ScopeChangePersistenceService(
                        projects, changes, new ObjectMapper());

        var reviewed = service.reviewChange(
                projectId, changeId, ScopeChangeReviewStatus.ACCEPTED);

        assertEquals(ScopeChangeReviewStatus.ACCEPTED,
                reviewed.getReviewStatus());
        assertNotNull(reviewed.getReviewedAt());
        assertThrows(
                com.briefready.backend.exception.ResourceConflictException.class,
                () -> service.reviewChange(
                        projectId, changeId, ScopeChangeReviewStatus.REJECTED));
    }
}
