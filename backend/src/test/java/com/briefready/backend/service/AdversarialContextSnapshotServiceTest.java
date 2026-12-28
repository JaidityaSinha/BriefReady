package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdversarialContextSnapshotServiceTest {
    @Test
    void capturesFullProjectContextAndStableContentHash() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Store")
                .originalRequest("Build a store with checkout.").build();
        Requirement requirement = Requirement.builder().id(requirementId).project(project)
                .title("Checkout").description("Customers can pay by card.")
                .status(RequirementStatus.CONFIRMED).approvalStatus(ApprovalStatus.APPROVED)
                .approvedTitle("Checkout").approvedDescription("Customers can pay by card.")
                .sourceText("pay by card").active(true).build();
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId)).thenReturn(List.of(requirement));
        var service = new AdversarialContextSnapshotService(projects, requirements,
                mock(EvidenceRepository.class), mock(ClarificationRepository.class),
                mock(DecisionRepository.class), mock(ScopeChangeRepository.class),
                mock(BriefVersionRepository.class), mock(RequirementRelationRepository.class),
                new ObjectMapper());

        var first = service.capture(projectId);
        var second = service.capture(projectId);

        assertEquals(first.contentHash(), second.contentHash());
        assertEquals(64, first.contentHash().length());
        var json = new ObjectMapper().readTree(first.content());
        assertEquals(project.getOriginalRequest(), json.get("project").get("originalRequest").asString());
        assertEquals(requirementId.toString(), json.get("requirements").get(0).get("id").asString());
        assertEquals("pay by card", json.get("requirements").get(0).get("sourceText").asString());
    }
}
