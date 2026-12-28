package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ProjectDashboardServiceTest {

    @Test
    void buildsProjectMetricsFromPersistedRecords() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Website")
                .build();
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        ScopeChangeRepository scopeChanges = mock(ScopeChangeRepository.class);
        when(projects.findByDeletedAtIsNullOrderByUpdatedAtDesc()).thenReturn(List.of(project));
        when(requirements.countByProjectIdAndActiveTrue(projectId)).thenReturn(5L);
        when(requirements.countByProjectIdAndActiveTrueAndApprovalStatus(
                projectId, ApprovalStatus.PENDING)).thenReturn(2L);
        when(clarifications.countByProjectIdAndStatusIn(
                projectId, List.of(ClarificationStatus.OPEN,
                        ClarificationStatus.ANSWERED))).thenReturn(1L);
        when(scopeChanges.countByProjectIdAndReviewStatus(
                projectId, ScopeChangeReviewStatus.PENDING)).thenReturn(3L);

        ProjectDashboardService service = new ProjectDashboardService(
                projects, requirements, clarifications, scopeChanges);

        var item = service.getDashboard().get(0);

        assertEquals(5L, item.getRequirementCount());
        assertEquals(2L, item.getPendingApprovalCount());
        assertEquals(1L, item.getOpenClarificationCount());
        assertEquals(3L, item.getPendingScopeChangeCount());
    }
}
