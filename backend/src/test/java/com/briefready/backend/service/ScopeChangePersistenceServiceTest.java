package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ScopeChangePersistenceServiceTest {

    @Test
    void persistsValidatedSecondRequestEvidenceAsProposalOnly() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Website").build();
        Requirement requirement = requirement(project, requirementId);
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        List<ScopeChange> savedChanges = new ArrayList<>();
        List<Evidence> savedEvidence = new ArrayList<>();
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        when(changes.save(any(ScopeChange.class))).thenAnswer(invocation -> {
            ScopeChange change = invocation.getArgument(0);
            change.setId(UUID.randomUUID());
            change.setCreatedAt(UtcDateTime.now());
            savedChanges.add(change);
            return change;
        });
        when(evidence.save(any(Evidence.class))).thenAnswer(invocation -> {
            Evidence item = invocation.getArgument(0);
            item.setId(UUID.randomUUID());
            item.setCreatedAt(UtcDateTime.now());
            savedEvidence.add(item);
            return item;
        });
        when(evidence.findByScopeChangeId(any()))
                .thenAnswer(invocation -> savedEvidence.stream()
                        .filter(item -> item.getScopeChange().getId()
                                .equals(invocation.getArgument(0)))
                        .toList());
        when(relations.save(any(RequirementRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ScopeChangePersistenceService service = service(
                projects, changes, mock(RequirementRepository.class), evidence,
                relations, mock(BriefVersioningService.class));

        String request = "Add analytics.";
        var result = service.persistPendingChanges(
                projectId, request,
                List.of(change("MODIFIED", requirementId, "analytics", 4, 13)),
                Map.of(requirementId, requirement));

        assertEquals(1, savedChanges.size());
        assertEquals(1, savedEvidence.size());
        assertEquals(ScopeChangeReviewStatus.PENDING,
                savedChanges.get(0).getReviewStatus());
        assertEquals(request, savedChanges.get(0).getNewClientRequest());
        assertEquals(EvidenceLifecycleStatus.PROPOSAL,
                savedEvidence.get(0).getLifecycleStatus());
        assertNull(savedEvidence.get(0).getRequirement());
        assertEquals(savedChanges.get(0), savedEvidence.get(0).getScopeChange());
        assertEquals("analytics", result.get(0).getEvidence().get(0).getSourceText());
        assertEquals(4, result.get(0).getEvidence().get(0).getStartOffset());
    }

    @Test
    void rejectsEvidenceWhoseOffsetsDoNotMatchTheSavedRequest() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        when(projects.findById(projectId)).thenReturn(Optional.of(project));
        ScopeChangePersistenceService service = service(
                projects, changes, mock(RequirementRepository.class), evidence,
                mock(RequirementRelationRepository.class),
                mock(BriefVersioningService.class));

        assertThrows(com.briefready.backend.exception.InvalidAiResponseException.class,
                () -> service.persistPendingChanges(projectId, "Add analytics.",
                        List.of(change("NEW", null, "analytics", 0, 9)), Map.of()));
        verifyNoInteractions(changes, evidence);
    }

    @Test
    void modifiedProposalPreservesApprovedStateAndAppliesOnlyOnce() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Website").build();
        Requirement requirement = requirement(project, requirementId);
        Evidence evidenceItem = Evidence.builder()
                .id(UUID.randomUUID())
                .project(project)
                .scopeChange(scopeChange(project, changeId, requirementId,
                        ScopeChangeType.MODIFIED))
                .sourceText("analytics")
                .startOffset(4)
                .endOffset(13)
                .lifecycleStatus(EvidenceLifecycleStatus.PROPOSAL)
                .build();
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.MODIFIED);
        evidenceItem.setScopeChange(change);
        change.setReviewStatus(ScopeChangeReviewStatus.PENDING);

        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidenceRepository = mock(EvidenceRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        when(changes.save(change)).thenReturn(change);
        when(requirements.findByIdAndProjectIdForUpdate(requirementId, projectId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        when(evidenceRepository.findByScopeChangeId(changeId))
                .thenReturn(List.of(evidenceItem));
        when(evidenceRepository.save(evidenceItem)).thenReturn(evidenceItem);
        when(relations.save(any(RequirementRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ScopeChangePersistenceService service = service(
                projects, changes, requirements, evidenceRepository, relations,
                versions);

        var first = service.applyChange(projectId, changeId, false);
        var retry = service.applyChange(projectId, changeId, false);

        assertEquals(first.getId(), retry.getId());
        assertEquals(requirementId, first.getResultingRequirementId());
        assertEquals("Public site", requirement.getApprovedTitle());
        assertEquals("Analytics", requirement.getTitle());
        assertEquals(RequirementStatus.CONFIRMED, requirement.getStatus());
        assertEquals(ApprovalStatus.PENDING, requirement.getApprovalStatus());
        assertEquals(EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW,
                evidenceItem.getLifecycleStatus());
        assertEquals(requirementId, evidenceItem.getRequirement().getId());
        verify(requirements, times(1)).save(requirement);
        verify(versions, times(1)).createNextMinorVersion(
                project, "Scope change incorporated: Analytics");
    }

    @Test
    void newProposalCreatesPendingRequirementAndAssociatesOnlyItsEvidence() {
        UUID projectId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        UUID evidenceId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ScopeChange change = scopeChange(project, changeId, null, ScopeChangeType.NEW);
        Evidence evidenceItem = Evidence.builder()
                .id(evidenceId)
                .project(project)
                .scopeChange(change)
                .sourceText("Add analytics.")
                .startOffset(0)
                .endOffset(14)
                .lifecycleStatus(EvidenceLifecycleStatus.PROPOSAL)
                .build();
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidenceRepository = mock(EvidenceRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        when(requirements.save(any(Requirement.class))).thenAnswer(invocation -> {
            Requirement requirement = invocation.getArgument(0);
            requirement.setId(UUID.randomUUID());
            return requirement;
        });
        when(evidenceRepository.findByScopeChangeId(changeId))
                .thenReturn(List.of(evidenceItem));
        when(evidenceRepository.save(evidenceItem)).thenReturn(evidenceItem);
        when(relations.save(any(RequirementRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ScopeChangePersistenceService service = service(
                projects, changes, requirements, evidenceRepository, relations,
                versions);

        var result = service.applyChange(projectId, changeId, false);

        assertNotNull(result.getResultingRequirementId());
        assertEquals(ApprovalStatus.PENDING,
                result.getRequirementReviewStatus());
        assertEquals(EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW,
                evidenceItem.getLifecycleStatus());
        assertEquals(result.getResultingRequirementId(),
                evidenceItem.getRequirement().getId());
        var created = org.mockito.ArgumentCaptor.forClass(Requirement.class);
        verify(requirements).save(created.capture());
        assertEquals("Analytics", created.getValue().getTitle());
        assertEquals(RequirementStatus.INFERRED, created.getValue().getStatus());
        assertEquals(ApprovalStatus.PENDING,
                created.getValue().getApprovalStatus());
        verify(versions).createNextMinorVersion(
                project, "Scope change incorporated: Analytics");
    }

    @Test
    void conflictingProposalRequiresExplicitConfirmation() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.CONFLICTING);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        ScopeChangePersistenceService service = service(
                projects, changes, requirements,
                mock(EvidenceRepository.class),
                mock(RequirementRelationRepository.class),
                mock(BriefVersioningService.class));

        assertThrows(ResourceConflictException.class,
                () -> service.applyChange(projectId, changeId, false));
        assertEquals(ScopeChangeReviewStatus.PENDING, change.getReviewStatus());
        verifyNoInteractions(requirements);
    }

    @Test
    void confirmedConflictingProposalReturnsExistingRequirementToReview() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = requirement(project, requirementId);
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.CONFLICTING);
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        EvidenceRepository evidence = mock(EvidenceRepository.class);
        RequirementRelationRepository relations =
                mock(RequirementRelationRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        when(requirements.findByIdAndProjectIdForUpdate(requirementId, projectId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        when(evidence.findByScopeChangeId(changeId)).thenReturn(List.of());
        when(relations.save(any(RequirementRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ScopeChangePersistenceService service = service(
                projects, changes, requirements, evidence, relations, versions);

        service.applyChange(projectId, changeId, true);

        assertEquals(ApprovalStatus.PENDING, requirement.getApprovalStatus());
        assertEquals("Public site", requirement.getApprovedTitle());
        assertEquals(ScopeChangeReviewStatus.ACCEPTED, change.getReviewStatus());
        verify(versions, times(1)).createNextMinorVersion(
                project, "Scope change incorporated: Analytics");
    }

    @Test
    void removalProposalHasSeparateDecisionAndPreservesOriginalRequirement() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = requirement(project, requirementId);
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.REMOVED);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        when(requirements.findByIdAndProjectIdForUpdate(requirementId, projectId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        ScopeChangePersistenceService service = service(
                projects, changes, requirements,
                mock(EvidenceRepository.class),
                mock(RequirementRelationRepository.class), versions);

        service.applyChange(projectId, changeId, false);
        assertTrue(requirement.isActive());
        assertEquals(ScopeRemovalReviewStatus.PENDING,
                change.getRemovalReviewStatus());
        service.reviewRemovalProposal(
                projectId, changeId, ScopeRemovalReviewStatus.APPROVED);
        service.reviewRemovalProposal(
                projectId, changeId, ScopeRemovalReviewStatus.APPROVED);

        assertFalse(requirement.isActive());
        assertEquals(ScopeChangeReviewStatus.ACCEPTED, change.getReviewStatus());
        assertEquals(ApprovalStatus.APPROVED, requirement.getApprovalStatus());
        verify(requirements, never()).delete(any());
        verify(versions, times(2)).createNextMinorVersion(eq(project), anyString());
    }

    @Test
    void rejectingRemovalProposalKeepsOriginalActiveAndApproved() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        Requirement requirement = requirement(project, requirementId);
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.REMOVED);
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        when(requirements.findByIdAndProjectIdForUpdate(requirementId, projectId))
                .thenReturn(Optional.of(requirement));
        when(requirements.save(requirement)).thenReturn(requirement);
        ScopeChangePersistenceService service = service(
                projects, changes, requirements, mock(EvidenceRepository.class),
                mock(RequirementRelationRepository.class), versions);

        service.applyChange(projectId, changeId, false);
        service.reviewRemovalProposal(
                projectId, changeId, ScopeRemovalReviewStatus.REJECTED);

        assertTrue(requirement.isActive());
        assertEquals(ApprovalStatus.APPROVED, requirement.getApprovalStatus());
        assertEquals(ScopeRemovalReviewStatus.REJECTED,
                change.getRemovalReviewStatus());
        verify(requirements, never()).delete(any());
        verify(versions, times(2)).createNextMinorVersion(eq(project), anyString());
    }

    @Test
    void rejectedProposalLeavesRequirementsUntouchedAndVersionsOnce() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ScopeChange change = scopeChange(
                project, changeId, requirementId, ScopeChangeType.MODIFIED);
        change.setReviewStatus(ScopeChangeReviewStatus.PENDING);
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByIdForUpdate(projectId))
                .thenReturn(Optional.of(project));
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        BriefVersioningService versions = mock(BriefVersioningService.class);
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId))
                .thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        ScopeChangePersistenceService service = service(
                projects, changes, requirements, mock(EvidenceRepository.class),
                mock(RequirementRelationRepository.class), versions);

        service.rejectChange(projectId, changeId);
        service.rejectChange(projectId, changeId);

        assertEquals(ScopeChangeReviewStatus.REJECTED, change.getReviewStatus());
        assertNull(change.getResultingRequirement());
        verifyNoInteractions(requirements);
        verify(versions, times(1)).createNextMinorVersion(
                project, "Scope change rejected: Analytics");
    }

    @Test
    void humanResolutionPreservesOriginalAiClassificationAndReasoning() {
        UUID projectId = UUID.randomUUID();
        UUID requirementId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Website").build();
        Requirement requirement = requirement(project, requirementId);
        ScopeChange change = scopeChange(project, changeId, requirementId,
                ScopeChangeType.NEEDS_CLARIFICATION);
        change.setAiSuggestedType(ScopeChangeType.CONFLICTING);
        change.setAiConfidence(0.31);
        change.setAiAffectedRequirementIds("[\"" + requirementId + "\"]");
        change.setReason("The AI could not determine whether the change replaces or coexists.");
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        RequirementRepository requirements = mock(RequirementRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount actorAccount = UserAccount.builder().id(actorId)
                .email("owner@example.com").displayName("Owner").passwordHash("hash").build();
        when(projects.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId)).thenReturn(Optional.of(change));
        when(changes.save(change)).thenReturn(change);
        when(requirements.findByIdAndProjectIdForUpdate(requirementId, projectId))
                .thenReturn(Optional.of(requirement));
        when(users.findById(actorId)).thenReturn(Optional.of(actorAccount));
        ScopeChangePersistenceService service = new ScopeChangePersistenceService(
                projects, changes, requirements, mock(EvidenceRepository.class),
                mock(RequirementRelationRepository.class), mock(BriefVersioningService.class),
                new EvidenceValidationService(), new ObjectMapper(), users,mock(AdversarialStalenessService.class));

        var result = service.resolveClassification(projectId, changeId,
                ScopeChangeType.MODIFIED, List.of(requirementId),
                new AuthenticatedUser(actorId, actorAccount.getEmail(),
                        actorAccount.getDisplayName(), UUID.randomUUID()));

        assertEquals(ScopeChangeType.MODIFIED, change.getChangeType());
        assertEquals(ScopeChangeType.CONFLICTING, change.getAiSuggestedType());
        assertEquals("The AI could not determine whether the change replaces or coexists.", change.getReason());
        assertEquals(actorId, result.getClassificationResolvedByUserId());
        assertNotNull(result.getClassificationResolvedAt());
        assertEquals(0.31, result.getAiConfidence());
        assertEquals(List.of(requirementId), result.getAiAffectedRequirementIds());
    }

    @Test
    void unresolvedClassificationCannotBeAccepted() {
        UUID projectId = UUID.randomUUID();
        UUID changeId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ScopeChange change = scopeChange(project, changeId, null,
                ScopeChangeType.NEEDS_CLARIFICATION);
        ProjectRepository projects = mock(ProjectRepository.class);
        ScopeChangeRepository changes = mock(ScopeChangeRepository.class);
        when(projects.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(changes.findByIdAndProjectIdForUpdate(changeId, projectId)).thenReturn(Optional.of(change));
        var service = service(projects, changes, mock(RequirementRepository.class),
                mock(EvidenceRepository.class), mock(RequirementRelationRepository.class),
                mock(BriefVersioningService.class));

        assertThrows(ResourceConflictException.class,
                () -> service.applyChange(projectId, changeId, false));
    }

    private ScopeChangePersistenceService service(
            ProjectRepository projects,
            ScopeChangeRepository changes,
            RequirementRepository requirements,
            EvidenceRepository evidence,
            RequirementRelationRepository relations,
            BriefVersioningService versions) {
        return new ScopeChangePersistenceService(projects, changes, requirements,
                evidence, relations, versions, new EvidenceValidationService(),
                new ObjectMapper(), mock(UserAccountRepository.class),mock(AdversarialStalenessService.class));
    }

    private Requirement requirement(Project project, UUID id) {
        return Requirement.builder()
                .id(id)
                .project(project)
                .title("Public site")
                .description("A responsive website.")
                .approvedTitle("Public site")
                .approvedDescription("A responsive website.")
                .status(RequirementStatus.CONFIRMED)
                .approvalStatus(ApprovalStatus.APPROVED)
                .build();
    }

    private ScopeChange scopeChange(
            Project project,
            UUID id,
            UUID requirementId,
            ScopeChangeType type) {
        return ScopeChange.builder()
                .id(id)
                .project(project)
                .changeType(type)
                .title("Analytics")
                .description("Add analytics.")
                .affectedRequirementIds(requirementId == null
                        ? "[]" : "[\"" + requirementId + "\"]")
                .impact(ScopeImpact.HIGH)
                .originalText("Public site\nA responsive website.")
                .proposedText(type == ScopeChangeType.REMOVED
                        ? null : "Analytics\nAdd analytics.")
                .newClientRequest("Add analytics.")
                .reason("The request changes the existing scope.")
                .reviewStatus(ScopeChangeReviewStatus.PENDING)
                .createdAt(UtcDateTime.now())
                .build();
    }

    private ScopeDriftChangeDTO change(
            String type, UUID requirementId, String quote, int start, int end) {
        return ScopeDriftChangeDTO.builder()
                .tempId("SD1")
                .title("Analytics")
                .changeType(type)
                .description("Add analytics.")
                .affectedRequirementIds(requirementId == null
                        ? List.of() : List.of(requirementId.toString()))
                .impact("HIGH")
                .reason("The request changes the existing scope.")
                .evidence(List.of(EvidenceDTO.builder()
                        .text(quote)
                        .startOffset(start)
                        .endOffset(end)
                        .build()))
                .build();
    }

}
