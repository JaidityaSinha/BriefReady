package com.briefready.backend.service;

import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BriefVersioningServiceTest {

    @Test
    void versionsCurrentBriefAndCarriesForwardAiOnlySuggestions() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID clarificationId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Login project")
                .originalRequest("Build login")
                .build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Login")
                .description("Users can log in.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.APPROVED)
                .sourceText("login")
                .build();
        Clarification clarification = Clarification.builder()
                .id(clarificationId)
                .project(project)
                .question("Which provider?")
                .answer("Use existing provider.")
                .status(ClarificationStatus.ANSWERED)
                .build();
        Decision decision = Decision.builder()
                .id(UUID.randomUUID())
                .project(project)
                .clarification(clarification)
                .decisionText("Use existing provider.")
                .approvalStatus(ApprovalStatus.PENDING)
                .build();
        BriefVersion previous = BriefVersion.builder()
                .id(UUID.randomUUID())
                .project(project)
                .versionNumber(1)
                .snapshot("""
                        {"projectOverview":"Login","conflicts":[],
                         "suggestedDeliverables":[{"title":"Login delivery",
                           "basedOn":["%s","%s"]}]}
                        """.formatted(requirementId, UUID.randomUUID()))
                .build();
        String previousSnapshot = previous.getSnapshot();

        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        DecisionRepository decisions = mock(DecisionRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersionRepository versions = mock(BriefVersionRepository.class);
        ScopeChangeRepository scopeChanges = mock(ScopeChangeRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(versions.findByProjectIdOrderByVersionNumberDesc(projectId))
                .thenReturn(List.of(previous));
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(java.util.Optional.of(project));
        when(versions.save(any(BriefVersion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(requirements.findByProjectId(projectId))
                .thenReturn(List.of(requirement));
        when(evidence.findByProjectId(projectId)).thenReturn(List.of());
        when(clarifications.findByProjectId(projectId))
                .thenReturn(List.of(clarification));
        when(decisions.findByProjectId(projectId)).thenReturn(List.of(decision));
        when(relations.findByProjectId(projectId)).thenReturn(List.of());
        when(scopeChanges.findByProjectIdOrderByCreatedAtDesc(projectId))
                .thenReturn(List.of());
        BriefVersioningService service = new BriefVersioningService(
                requirements, evidence, clarifications, decisions, relations,
                versions, scopeChanges, projects, new ObjectMapper());

        BriefVersion created = service.createNextVersion(
                project, "Clarification answered");

        assertEquals(2, created.getVersionNumber());
        assertEquals("1.1", BriefVersioningService.versionLabel(
                created.getVersionNumber()));
        JsonNode snapshot = new ObjectMapper().readTree(created.getSnapshot());
        assertEquals("1.1", snapshot.get("versionLabel").asString());
        assertEquals(previousSnapshot, previous.getSnapshot());
        assertEquals("Login", snapshot.get("projectOverview").asString());
        assertEquals("APPROVED", snapshot.get("requirements").get(0)
                .get("approvalStatus").asString());
        assertEquals(clarificationId.toString(),
                snapshot.get("clarifications").get(0).get("id").asString());
        assertEquals("PENDING", snapshot.get("decisions").get(0)
                .get("approvalStatus").asString());
        assertEquals("Login delivery", snapshot.get("suggestedDeliverables")
                .get(0).get("title").asString());
        assertEquals(1, snapshot.get("suggestedDeliverables")
                .get(0).get("basedOn").size());
        assertEquals(requirementId.toString(), snapshot.get("suggestedDeliverables")
                .get(0).get("basedOn").get(0).asString());
    }
}
