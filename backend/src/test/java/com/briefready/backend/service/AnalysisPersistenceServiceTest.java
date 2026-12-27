package com.briefready.backend.service;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.*;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AnalysisPersistenceServiceTest {

    @Test
    void persistsEvidenceRelationshipsAndInitialBriefSnapshot() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersionRepository versions = mock(BriefVersionRepository.class);
        ProjectMembershipService memberships = mock(ProjectMembershipService.class);

        when(projects.save(any(Project.class))).thenAnswer(invocation -> {
            Project project = invocation.getArgument(0);
            project.setId(UUID.randomUUID());
            return project;
        });
        when(requirements.save(any(Requirement.class))).thenAnswer(invocation -> {
            Requirement requirement = invocation.getArgument(0);
            requirement.setId(UUID.randomUUID());
            return requirement;
        });
        when(evidence.save(any(Evidence.class))).thenAnswer(invocation -> {
            Evidence record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });
        when(clarifications.save(any(Clarification.class))).thenAnswer(invocation -> {
            Clarification record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });
        when(relations.save(any(RequirementRelation.class))).thenAnswer(invocation -> {
            RequirementRelation relation = invocation.getArgument(0);
            relation.setId(UUID.randomUUID());
            return relation;
        });

        AnalysisPersistenceService service = new AnalysisPersistenceService(
                projects, requirements, evidence, clarifications, relations,
                versions, new ObjectMapper(), memberships);
        AnalysisResponseDTO response = analysisResponse();
        UUID ownerId = UUID.randomUUID();

        Project savedProject = service.persistAnalysis(
                "Build login", response, ownerId);
        verify(memberships).createOwnerMembership(savedProject, ownerId);

        ArgumentCaptor<RequirementRelation> relationCaptor =
                ArgumentCaptor.forClass(RequirementRelation.class);
        verify(relations, times(2)).save(relationCaptor.capture());
        List<RequirementRelation> savedRelations = relationCaptor.getAllValues();
        RequirementRelation savedRelation = savedRelations.stream()
                .filter(relation -> relation.getSourceNodeType()
                        .equals("REQUIREMENT"))
                .findFirst().orElseThrow();
        RequirementRelation sourceRelation = savedRelations.stream()
                .filter(relation -> relation.getTargetNodeType().equals("SOURCE"))
                .findFirst().orElseThrow();
        assertEquals("REQUIREMENT", savedRelation.getSourceNodeType());
        assertEquals("EVIDENCE", savedRelation.getTargetNodeType());
        assertEquals("The request explicitly asks for login.",
                savedRelation.getReason());
        assertNotNull(savedRelation.getSourceNodeId());
        assertNotNull(savedRelation.getTargetNodeId());
        assertEquals("EVIDENCE", sourceRelation.getSourceNodeType());
        assertEquals("SOURCE", sourceRelation.getTargetNodeType());
        assertEquals(savedProject.getId(), sourceRelation.getTargetNodeId());

        ArgumentCaptor<BriefVersion> versionCaptor =
                ArgumentCaptor.forClass(BriefVersion.class);
        verify(versions).save(versionCaptor.capture());
        BriefVersion version = versionCaptor.getValue();
        assertEquals(savedProject, version.getProject());
        assertEquals(1, version.getVersionNumber());

        JsonNode snapshot = new ObjectMapper().readTree(version.getSnapshot());
        assertEquals("Build login", snapshot.get("originalRequest").asString());
        assertEquals("Login", snapshot.get("requirements").get(0)
                .get("title").asString());
        assertEquals("PENDING", snapshot.get("requirements").get(0)
                .get("approvalStatus").asString());
        assertEquals("Login details?", snapshot.get("clarifications").get(0)
                .get("question").asString());
        assertEquals("Deliver login", snapshot.get("suggestedDeliverables")
                .get(0).get("title").asString());
        assertEquals(savedRelation.getSourceNodeId().toString(),
                snapshot.get("suggestedDeliverables").get(0)
                        .get("basedOn").get(0).asString());
        assertEquals(savedRelation.getReason(), snapshot.get("relationships")
                .get(0).get("reason").asString());
        assertEquals(2, snapshot.get("relationships").size());
    }

    @Test
    void truncatesLongProjectOverviewToDatabaseColumnLimit() {
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.save(any(Project.class))).thenAnswer(invocation ->
                invocation.getArgument(0));
        AnalysisPersistenceService service = new AnalysisPersistenceService(
                projects, mock(RequirementRepository.class),
                mock(EvidenceRepository.class), mock(ClarificationRepository.class),
                mock(RequirementRelationRepository.class),
                mock(BriefVersionRepository.class), new ObjectMapper(),
                mock(ProjectMembershipService.class));

        String longOverview = "😀".repeat(201);
        AnalysisResponseDTO response = AnalysisResponseDTO.builder()
                .projectOverview(longOverview)
                .build();

        Project project = service.createProject("request", response);

        assertEquals(200, project.getName().codePointCount(
                0, project.getName().length()));
    }

    @Test
    void persistsAiProjectTitleAndLimitsItToTenWords() {
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.save(any(Project.class))).thenAnswer(invocation ->
                invocation.getArgument(0));
        AnalysisPersistenceService service = new AnalysisPersistenceService(
                projects, mock(RequirementRepository.class),
                mock(EvidenceRepository.class), mock(ClarificationRepository.class),
                mock(RequirementRelationRepository.class),
                mock(BriefVersionRepository.class), new ObjectMapper(),
                mock(ProjectMembershipService.class));
        AnalysisResponseDTO response = AnalysisResponseDTO.builder()
                .projectTitle("A concise title for this new software project indeed today generated")
                .projectOverview("A much longer overview should not be used.")
                .build();

        Project project = service.createProject("request", response);

        assertEquals(
                "A concise title for this new software project indeed today...",
                project.getName());
        assertEquals(10, project.getName().split("\\s+").length);
    }

    private AnalysisResponseDTO analysisResponse() {
        RequirementAnalysisDTO requirement = RequirementAnalysisDTO.builder()
                .tempId("R1")
                .title("Login")
                .description("Users can log in.")
                .classification("EXPLICIT")
                .evidence(List.of(EvidenceDTO.builder()
                        .tempId("E1")
                        .text("login")
                        .startOffset(6)
                        .endOffset(11)
                        .build()))
                .build();

        return AnalysisResponseDTO.builder()
                .projectTitle("Login feature")
                .projectOverview("Login feature")
                .requirements(List.of(requirement))
                .ambiguities(List.of(AmbiguityDTO.builder()
                        .tempId("A1")
                        .phrase("login")
                        .issue("The authentication method is unclear.")
                        .question("Login details?")
                        .build()))
                .suggestedDeliverables(List.of(SuggestedDeliverableDTO.builder()
                        .tempId("D1")
                        .title("Deliver login")
                        .description("Implement login.")
                        .basedOn(List.of("R1"))
                        .build()))
                .suggestedRelationships(List.of(
                        SuggestedRelationshipDTO.builder()
                                .sourceTempId("R1")
                                .targetTempId("E1")
                                .type("EXTRACTED_FROM")
                                .reason("The request explicitly asks for login.")
                                .build()))
                .build();
    }
}
