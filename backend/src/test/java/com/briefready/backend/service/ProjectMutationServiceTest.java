package com.briefready.backend.service;

import com.briefready.backend.dto.request.*;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMutationServiceTest {

    @Test
    void createsManualRequirementAsMissingAndPending() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Project").build();
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(requirements.save(any(Requirement.class))).thenAnswer(invocation -> {
            Requirement requirement = invocation.getArgument(0);
            requirement.setId(UUID.randomUUID());
            return requirement;
        });
        ProjectMutationService service = service(
                projects, requirements, mock(EvidenceRepository.class),
                mock(ClarificationRepository.class), mock(DecisionRepository.class),
                mock(RequirementRelationRepository.class), versioning);

        var result = service.createRequirement(projectId,
                CreateRequirementRequest.builder()
                        .title("  New requirement  ")
                        .description("A manual addition.")
                        .build());

        assertEquals("New requirement", result.getTitle());
        assertEquals(RequirementStatus.INFERRED, result.getStatus());
        assertEquals(ApprovalStatus.PENDING, result.getApprovalStatus());
        assertEquals(RequirementStatus.INFERRED, result.getStatus());
        verify(versioning).createNextMajorVersion(project,
                "Requirement added: New requirement");
    }

    @Test
    void approvalChangesAreVersionedOnlyWhenStateChanges() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Login")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.PENDING)
                .build();
        RequirementRepository requirements = mock(RequirementRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(requirements.findById(requirementId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        ProjectMutationService service = service(
                projects, requirements,
                mock(EvidenceRepository.class), mock(ClarificationRepository.class),
                mock(DecisionRepository.class),
                mock(RequirementRelationRepository.class), versioning);

        assertEquals(ApprovalStatus.APPROVED,
                service.approveRequirement(projectId, requirementId)
                        .getApprovalStatus());
        service.approveRequirement(projectId, requirementId);

        verify(requirements, times(1)).save(requirement);
        verify(versioning, times(1)).createNextMajorVersion(
                project, "Requirement approved: Login");
    }

    @Test
    void editingAnApprovedRequirementReturnsItToPendingReview() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Original")
                .description("Original wording.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.APPROVED)
                .build();
        RequirementRepository requirements = mock(RequirementRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(requirements.findById(requirementId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        ProjectMutationService service = service(
                projects, requirements,
                mock(EvidenceRepository.class), mock(ClarificationRepository.class),
                mock(DecisionRepository.class),
                mock(RequirementRelationRepository.class), versioning);

        var result = service.updateRequirement(projectId, requirementId,
                UpdateRequirementRequest.builder()
                        .title("Revised")
                        .description("New wording.")
                        .expectedVersionNumber(0)
                        .build());

        assertEquals(ApprovalStatus.PENDING, result.getApprovalStatus());
        assertEquals("Original", result.getApprovedTitle());
        assertEquals("Original wording.", result.getApprovedDescription());
        verify(versioning).createNextMajorVersion(
                project, "Requirement updated: Revised");
    }

    @Test
    void approvingModifiedStatePromotesOnlyItsProposalEvidenceOnce() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Revised")
                .description("Expanded wording.")
                .approvedTitle("Original")
                .approvedDescription("Original wording.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.PENDING)
                .build();
        ScopeChange change = ScopeChange.builder()
                .id(changeId)
                .project(project)
                .resultingRequirement(requirement)
                .reviewStatus(ScopeChangeReviewStatus.ACCEPTED)
                .requirementReviewStatus(ApprovalStatus.PENDING)
                .build();
        Evidence proposedEvidence = Evidence.builder()
                .id(UUID.randomUUID())
                .project(project)
                .requirement(requirement)
                .scopeChange(change)
                .sourceText("Expanded wording")
                .lifecycleStatus(EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW)
                .build();
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        when(requirements.findById(requirementId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        when(changes.findByResultingRequirementIdAndRequirementReviewStatusIn(
                requirementId,
                List.of(ApprovalStatus.PENDING, ApprovalStatus.REJECTED)))
                .thenReturn(List.of(change));
        when(changes.save(change)).thenReturn(change);
        when(evidence.findByScopeChangeId(changeId))
                .thenReturn(List.of(proposedEvidence));
        when(evidence.saveAll(anyList())).thenAnswer(invocation ->
                invocation.getArgument(0));
        ProjectMutationService service = new ProjectMutationService(
                projects, requirements, evidence,
                mock(ClarificationRepository.class), mock(DecisionRepository.class),
                mock(RequirementRelationRepository.class), changes, versioning,
                mock(AdversarialStalenessService.class));

        service.approveRequirement(projectId, requirementId);
        service.approveRequirement(projectId, requirementId);

        assertEquals("Revised", requirement.getApprovedTitle());
        assertEquals(ApprovalStatus.APPROVED, change.getRequirementReviewStatus());
        assertEquals(EvidenceLifecycleStatus.ACTIVE,
                proposedEvidence.getLifecycleStatus());
        verify(changes, times(1)).save(change);
        verify(versioning, times(1)).createNextMinorVersion(
                project, "Scope change approved: Revised");
        verify(versioning, never()).createNextMajorVersion(any(), anyString());
    }

    @Test
    void answersClarificationWithoutFabricatingDecisionAndRequiresAnswerForDecision() {
        UUID projectId = UUID.randomUUID();
        UUID clarificationId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Clarification clarification = Clarification.builder()
                .id(clarificationId)
                .project(project)
                .question("Which login provider?")
                .status(ClarificationStatus.OPEN)
                .build();
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        DecisionRepository decisions = mock(DecisionRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(clarifications.findById(clarificationId))
                .thenReturn(Optional.of(clarification));
        when(clarifications.save(clarification)).thenReturn(clarification);
        ProjectMutationService service = service(
                projects,
                mock(RequirementRepository.class), mock(EvidenceRepository.class),
                clarifications, decisions, relations, versioning);

        var answered = service.answerClarification(
                projectId, clarificationId,
                ClarificationAnswerRequest.builder()
                        .answer("Use the client's existing provider.")
                        .expectedVersionNumber(0)
                        .build());

        assertEquals(ClarificationStatus.ANSWERED, answered.getStatus());
        assertEquals("Use the client's existing provider.", answered.getAnswer());
        verifyNoInteractions(decisions);

        when(decisions.save(any(Decision.class))).thenAnswer(invocation -> {
            Decision decision = invocation.getArgument(0);
            decision.setId(UUID.randomUUID());
            return decision;
        });
        var decision = service.createDecision(
                projectId, clarificationId,
                CreateDecisionRequest.builder()
                        .decisionText("Use the existing provider.")
                        .build());

        assertEquals(ApprovalStatus.PENDING, decision.getApprovalStatus());
        var relationCaptor = org.mockito.ArgumentCaptor
                .forClass(RequirementRelation.class);
        verify(relations).save(relationCaptor.capture());
        assertEquals(decision.getId(), relationCaptor.getValue().getSourceNodeId());
        assertEquals(clarificationId,
                relationCaptor.getValue().getTargetNodeId());
        assertEquals("DECISION", relationCaptor.getValue().getSourceNodeType());
        assertEquals("CLARIFICATION",
                relationCaptor.getValue().getTargetNodeType());
        verify(versioning, times(2)).createNextMajorVersion(
                eq(project), anyString());
    }

    @Test
    void cannotRecordDecisionOrResolveClarificationBeforeAnswer() {
        UUID projectId = UUID.randomUUID();
        UUID clarificationId = UUID.randomUUID();
        Clarification clarification = Clarification.builder()
                .id(clarificationId)
                .project(Project.builder().id(projectId).build())
                .question("Which payment provider?")
                .status(ClarificationStatus.OPEN)
                .build();
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(clarification.getProject()));
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(clarifications.findById(clarificationId))
                .thenReturn(Optional.of(clarification));
        ProjectMutationService service = service(
                projects,
                mock(RequirementRepository.class), mock(EvidenceRepository.class),
                clarifications, mock(DecisionRepository.class),
                mock(RequirementRelationRepository.class), versioning);

        assertThrows(ResourceConflictException.class,
                () -> service.resolveClarification(projectId, clarificationId));
        assertThrows(ResourceConflictException.class,
                () -> service.createDecision(projectId, clarificationId,
                        CreateDecisionRequest.builder()
                                .decisionText("Use Provider A")
                                .build()));
        verifyNoInteractions(versioning);
    }

    @Test
    void deletingRequirementCleansGraphAndEvidenceButPreservesClarification() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = Requirement.builder()
                .id(requirementId)
                .project(project)
                .title("Remove me")
                .status(RequirementStatus.INFERRED)
                .approvalStatus(ApprovalStatus.PENDING)
                .build();
        Evidence evidence = Evidence.builder()
                .id(UUID.randomUUID())
                .project(project)
                .requirement(requirement)
                .sourceText("evidence")
                .build();
        Clarification clarification = Clarification.builder()
                .id(UUID.randomUUID())
                .project(project)
                .requirement(requirement)
                .question("Retain this question")
                .status(ClarificationStatus.OPEN)
                .build();
        RequirementRelation relation = RequirementRelation.builder()
                .id(UUID.randomUUID())
                .project(project)
                .sourceNodeId(requirementId)
                .sourceNodeType("REQUIREMENT")
                .targetNodeId(evidence.getId())
                .targetNodeType("EVIDENCE")
                .relationType(RelationType.EXTRACTED_FROM)
                .build();
        RequirementRepository requirements = mock(RequirementRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        EvidenceRepository evidences = mock(EvidenceRepository.class);
        ClarificationRepository clarifications =
                mock(ClarificationRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersioningService versioning = mock(BriefVersioningService.class);
        when(requirements.findById(requirementId))
                .thenReturn(Optional.of(requirement));
        when(evidences.findByProjectId(projectId)).thenReturn(List.of(evidence));
        when(clarifications.findByProjectId(projectId))
                .thenReturn(List.of(clarification));
        when(relations.findByProjectId(projectId)).thenReturn(List.of(relation));
        ProjectMutationService service = service(
                projects, requirements, evidences,
                clarifications, mock(DecisionRepository.class), relations,
                versioning);

        service.deleteRequirement(projectId, requirementId);

        assertNull(clarification.getRequirement());
        verify(relations).deleteAll(List.of(relation));
        verify(evidences).deleteAll(List.of(evidence));
        verify(requirements).delete(requirement);
        verify(versioning).createNextMajorVersion(
                project, "Requirement removed: Remove me");
    }

    private ProjectMutationService service(
            ProjectRepository projects,
            RequirementRepository requirements,
            EvidenceRepository evidence,
            ClarificationRepository clarifications,
            DecisionRepository decisions,
            RequirementRelationRepository relations,
            BriefVersioningService versioning) {
        return new ProjectMutationService(projects, requirements, evidence,
                clarifications, decisions, relations,
                mock(ScopeChangeRepository.class), versioning,mock(AdversarialStalenessService.class));
    }
}
