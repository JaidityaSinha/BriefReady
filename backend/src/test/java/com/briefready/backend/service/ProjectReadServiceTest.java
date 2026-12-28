package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectReadServiceTest {

    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final RequirementRepository requirements =
            mock(RequirementRepository.class);
    private final EvidenceRepository evidence = mock(EvidenceRepository.class);
    private final ClarificationRepository clarifications =
            mock(ClarificationRepository.class);
    private final DecisionRepository decisions = mock(DecisionRepository.class);
    private final RequirementRelationRepository relations =
            mock(RequirementRelationRepository.class);
    private final BriefVersionRepository versions =
            mock(BriefVersionRepository.class);
    private final ScopeChangeRepository scopeChanges =
            mock(ScopeChangeRepository.class);

    private final ProjectReadService service = new ProjectReadService(
            projects, requirements, evidence, clarifications, decisions,
            relations, versions, scopeChanges, new ObjectMapper());

    @Test
    void mapsProjectResourcesToDtosAndReturnsPersistedGraph() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID evidenceId = UUID.randomUUID();
        Project project = Project.builder()
                .id(projectId)
                .name("Login project")
                .originalRequest("Build login")
                .createdAt(UtcDateTime.now())
                .updatedAt(UtcDateTime.now())
                .build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Login")
                .description("Users can log in.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.PENDING)
                .sourceText("login")
                .createdAt(UtcDateTime.now())
                .build();
        Evidence evidenceRecord = Evidence.builder()
                .id(evidenceId)
                .project(project)
                .requirement(requirement)
                .sourceText("login")
                .startOffset(6)
                .endOffset(11)
                .createdAt(UtcDateTime.now())
                .build();
        RequirementRelation relation = RequirementRelation.builder()
                .id(UUID.randomUUID())
                .project(project)
                .sourceNodeId(requirementId)
                .sourceNodeType("REQUIREMENT")
                .targetNodeId(evidenceId)
                .targetNodeType("EVIDENCE")
                .relationType(RelationType.EXTRACTED_FROM)
                .reason("Exact source passage")
                .build();

        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId))
                .thenReturn(List.of(requirement));
        when(evidence.findByProjectId(projectId))
                .thenReturn(List.of(evidenceRecord));
        when(clarifications.findByProjectId(projectId))
                .thenReturn(List.of());
        when(decisions.findByProjectId(projectId)).thenReturn(List.of());
        when(relations.findByProjectId(projectId)).thenReturn(List.of(relation));
        when(scopeChanges.findByProjectIdOrderByCreatedAtDesc(projectId))
                .thenReturn(List.of());

        assertEquals("Build login", service.getProject(projectId).getOriginalRequest());
        assertEquals(ApprovalStatus.PENDING,
                service.getRequirements(projectId).get(0).getApprovalStatus());
        assertEquals(6, service.getEvidence(projectId).get(0).getStartOffset());

        var graph = service.getGraph(projectId);
        assertEquals(3, graph.getNodes().size());
        assertEquals(2, graph.getEdges().size());
        assertEquals("REQUIREMENT",
                graph.getNodes().stream()
                        .filter(node -> node.getId().equals(requirementId.toString()))
                        .findFirst().orElseThrow().getType());
        assertEquals("login", graph.getNodes().stream()
                .filter(node -> node.getId().equals(evidenceId.toString()))
                .findFirst().orElseThrow().getData().get("sourceText"));
        assertEquals("Exact source passage", graph.getEdges().get(0).getReason());
        assertTrue(graph.getEdges().stream().anyMatch(edge ->
                edge.getSource().equals(evidenceId.toString())
                        && edge.getTarget().equals(projectId.toString())));
    }

    @Test
    void rejectsPersistedEdgesThatReferenceUnknownOrMismatchedNodes() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        RequirementRelation invalidRelation = RequirementRelation.builder()
                .id(UUID.randomUUID())
                .project(project)
                .sourceNodeId(UUID.randomUUID())
                .sourceNodeType("REQUIREMENT")
                .targetNodeId(UUID.randomUUID())
                .targetNodeType("EVIDENCE")
                .relationType(RelationType.EXTRACTED_FROM)
                .build();

        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(project));
        when(requirements.findByProjectId(projectId)).thenReturn(List.of());
        when(evidence.findByProjectId(projectId)).thenReturn(List.of());
        when(clarifications.findByProjectId(projectId)).thenReturn(List.of());
        when(decisions.findByProjectId(projectId)).thenReturn(List.of());
        when(relations.findByProjectId(projectId))
                .thenReturn(List.of(invalidRelation));

        assertThrows(IllegalStateException.class,
                () -> service.getGraph(projectId));
    }

    @Test
    void parsesHistoricalSnapshotAndReturnsNotFoundForMissingResources() {
        UUID projectId = UUID.randomUUID();
        BriefVersion version = BriefVersion.builder()
                .id(UUID.randomUUID())
                .project(Project.builder().id(projectId).build())
                .versionNumber(1)
                .majorVersion(1)
                .minorVersion(0)
                .snapshot("{\"projectOverview\":\"Login\",\"versionLabel\":\"1.0\"}")
                .changeSummary("Initial")
                .createdAt(UtcDateTime.now())
                .build();
        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.of(version.getProject()));
        when(versions.findByProjectIdAndVersionNumber(projectId, 1))
                .thenReturn(Optional.of(version));

        var result = service.getBriefVersion(projectId, 1);
        assertEquals("1.0.0", result.getVersionLabel());
        assertEquals(1, result.getMajorVersion());
        assertEquals(0, result.getMinorVersion());
        assertEquals(0, result.getPatchVersion());
        assertEquals("1.0.0", result.getSnapshot().get("versionLabel").asString());
        assertEquals(0, result.getSnapshot().get("patchVersion").asInt());
        assertEquals("{\"projectOverview\":\"Login\",\"versionLabel\":\"1.0\"}", version.getSnapshot());
        assertEquals("Login", result.getSnapshot()
                .get("projectOverview").asString());

        when(projects.findByIdAndDeletedAtIsNull(projectId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getRequirements(projectId));
    }
}
