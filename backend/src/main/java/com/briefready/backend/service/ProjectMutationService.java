package com.briefready.backend.service;

import com.briefready.backend.dto.request.*;
import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class ProjectMutationService {

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final ClarificationRepository clarificationRepository;
    private final DecisionRepository decisionRepository;
    private final RequirementRelationRepository relationRepository;
    private final ScopeChangeRepository scopeChangeRepository;
    private final BriefVersioningService briefVersioningService;
    private final AdversarialStalenessService adversarialStalenessService;

    public ProjectMutationService(
            ProjectRepository projectRepository,
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            RequirementRelationRepository relationRepository,
            ScopeChangeRepository scopeChangeRepository,
            BriefVersioningService briefVersioningService,
            AdversarialStalenessService adversarialStalenessService) {

        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.relationRepository = relationRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.briefVersioningService = briefVersioningService;
        this.adversarialStalenessService = adversarialStalenessService;
    }

    @Transactional
    public RequirementResponseDTO createRequirement(
            UUID projectId, CreateRequirementRequest request) {

        Project project = requireProjectForUpdate(projectId);

        Requirement requirement = requirementRepository.save(
                Requirement.builder()
                        .project(project)
                        .title(request.getTitle().trim())
                        .description(request.getDescription())
                        .status(RequirementStatus.INFERRED)
                        .approvalStatus(ApprovalStatus.PENDING)
                        .build()
        );

        briefVersioningService.createNextMajorVersion(
                project,
                "Requirement added: " + requirement.getTitle()
        );

        return toRequirementResponse(requirement, projectId);
    }

    @Transactional
    public RequirementResponseDTO updateRequirement(
            UUID projectId,
            UUID requirementId,
            UpdateRequirementRequest request) {

        requireProjectForUpdate(projectId);
        requireCurrentVersion(projectId, request.getExpectedVersionNumber());

        Requirement requirement = requireRequirement(
                projectId, requirementId
        );

        boolean wasApproved = requirement.getApprovalStatus() == ApprovalStatus.APPROVED
                || requirement.getApprovedTitle() != null;

        boolean changed =
                !Objects.equals(
                        requirement.getTitle(),
                        request.getTitle().trim()
                )
                        || !Objects.equals(
                        requirement.getDescription(),
                        request.getDescription()
                );

        if (changed) {
            preserveApprovedContent(requirement);

            requirement.setTitle(request.getTitle().trim());
            requirement.setDescription(request.getDescription());
            requirement.setApprovalStatus(ApprovalStatus.PENDING);

            requirementRepository.save(requirement);

            briefVersioningService.createNextMajorVersion(
                    requirement.getProject(),
                    "Requirement updated: " + requirement.getTitle()
            );
            if (wasApproved) adversarialStalenessService.markProjectStale(projectId,
                    "An approved requirement was modified.");
        }

        return toRequirementResponse(requirement, projectId);
    }

    @Transactional
    public RequirementResponseDTO approveRequirement(
            UUID projectId, UUID requirementId) {

        return updateRequirementApproval(
                projectId, requirementId, ApprovalStatus.APPROVED
        );
    }

    @Transactional
    public RequirementResponseDTO rejectRequirement(
            UUID projectId, UUID requirementId) {

        return updateRequirementApproval(
                projectId, requirementId, ApprovalStatus.REJECTED
        );
    }

    @Transactional
    public void deleteRequirement(UUID projectId, UUID requirementId) {

        requireProjectForUpdate(projectId);

        Requirement requirement = requireRequirement(
                projectId, requirementId
        );

        boolean wasApproved = requirement.getApprovalStatus() == ApprovalStatus.APPROVED
                || requirement.getApprovedTitle() != null;

        UUID requirementUuid = requirement.getId();

        List<Evidence> linkedEvidence = evidenceRepository
                .findByProjectId(projectId)
                .stream()
                .filter(item ->
                        item.getRequirement() != null
                                && requirementUuid.equals(
                                item.getRequirement().getId()
                        )
                )
                .toList();

        List<Evidence> proposalEvidence = linkedEvidence.stream()
                .filter(item -> item.getScopeChange() != null)
                .toList();

        List<Evidence> evidenceToDelete = linkedEvidence.stream()
                .filter(item -> item.getScopeChange() == null)
                .toList();

        proposalEvidence.forEach(item -> {
            item.setRequirement(null);
            item.setLifecycleStatus(EvidenceLifecycleStatus.PROPOSAL);
        });

        evidenceRepository.saveAll(proposalEvidence);

        List<ScopeChange> linkedChanges = scopeChangeRepository
                .findByResultingRequirementId(requirementUuid);

        linkedChanges.forEach(item ->
                item.setResultingRequirement(null)
        );

        scopeChangeRepository.saveAll(linkedChanges);

        Set<UUID> removedNodeIds = new HashSet<>();
        removedNodeIds.add(requirementUuid);

        evidenceToDelete.stream()
                .map(Evidence::getId)
                .forEach(removedNodeIds::add);

        List<RequirementRelation> affectedRelations =
                relationRepository.findByProjectId(projectId)
                        .stream()
                        .filter(relation ->
                                removedNodeIds.contains(
                                        relation.getSourceNodeId()
                                )
                                        || removedNodeIds.contains(
                                        relation.getTargetNodeId()
                                )
                        )
                        .toList();

        relationRepository.deleteAll(affectedRelations);
        relationRepository.flush();

        evidenceRepository.deleteAll(evidenceToDelete);
        evidenceRepository.flush();

        List<Clarification> linkedClarifications =
                clarificationRepository.findByProjectId(projectId)
                        .stream()
                        .filter(item ->
                                item.getRequirement() != null
                                        && requirementUuid.equals(
                                        item.getRequirement().getId()
                                )
                        )
                        .toList();

        linkedClarifications.forEach(item ->
                item.setRequirement(null)
        );

        clarificationRepository.saveAll(linkedClarifications);

        requirementRepository.delete(requirement);
        requirementRepository.flush();

        briefVersioningService.createNextMajorVersion(
                requirement.getProject(),
                "Requirement removed: " + requirement.getTitle()
        );
        if (wasApproved) adversarialStalenessService.markProjectStale(projectId,
                "An approved requirement was removed.");
    }

    @Transactional
    public ClarificationResponseDTO answerClarification(
            UUID projectId,
            UUID clarificationId,
            ClarificationAnswerRequest request) {

        requireProjectForUpdate(projectId);
        requireCurrentVersion(projectId, request.getExpectedVersionNumber());

        Clarification clarification =
                requireClarification(projectId, clarificationId);

        if (clarification.getStatus() == ClarificationStatus.RESOLVED
                || clarification.getStatus() == ClarificationStatus.DISMISSED) {

            throw new ResourceConflictException(
                    "Resolved or dismissed clarifications cannot be changed"
            );
        }

        String answer = request.getAnswer().trim();

        boolean changed =
                !Objects.equals(clarification.getAnswer(), answer)
                        || clarification.getStatus() != ClarificationStatus.ANSWERED;

        if (changed) {
            clarification.setAnswer(answer);
            clarification.setStatus(ClarificationStatus.ANSWERED);

            clarificationRepository.save(clarification);

            briefVersioningService.createNextMajorVersion(
                    clarification.getProject(),
                    "Clarification answered: " + clarification.getQuestion()
            );
            if (clarification.getRequirement() != null) {
                adversarialStalenessService.markProjectStale(projectId,
                        "A clarification materially changed a requirement.");
            }
        }

        return toClarificationResponse(clarification, projectId);
    }

    @Transactional
    public ClarificationResponseDTO resolveClarification(
            UUID projectId, UUID clarificationId) {

        requireProjectForUpdate(projectId);

        Clarification clarification =
                requireClarification(projectId, clarificationId);

        if (clarification.getAnswer() == null
                || clarification.getAnswer().isBlank()) {

            throw new ResourceConflictException(
                    "A clarification must be answered before it can be resolved"
            );
        }

        if (clarification.getStatus() == ClarificationStatus.DISMISSED) {
            throw new ResourceConflictException(
                    "Dismissed clarifications cannot be resolved"
            );
        }

        if (clarification.getStatus() != ClarificationStatus.RESOLVED) {
            clarification.setStatus(ClarificationStatus.RESOLVED);

            clarificationRepository.save(clarification);

            briefVersioningService.createNextMajorVersion(
                    clarification.getProject(),
                    "Clarification resolved: " + clarification.getQuestion()
            );
            if (clarification.getRequirement() != null) {
                adversarialStalenessService.markProjectStale(projectId,
                        "A clarification materially changed a requirement.");
            }
        }

        return toClarificationResponse(clarification, projectId);
    }

    @Transactional
    public DecisionResponseDTO createDecision(
            UUID projectId,
            UUID clarificationId,
            CreateDecisionRequest request) {

        requireProjectForUpdate(projectId);

        Clarification clarification =
                requireClarification(projectId, clarificationId);

        if (clarification.getAnswer() == null
                || clarification.getAnswer().isBlank()) {

            throw new ResourceConflictException(
                    "A decision cannot be recorded for an unanswered clarification"
            );
        }

        Decision decision = decisionRepository.save(
                Decision.builder()
                        .project(clarification.getProject())
                        .clarification(clarification)
                        .decisionText(request.getDecisionText().trim())
                        .approvalStatus(ApprovalStatus.PENDING)
                        .build()
        );

        relationRepository.save(
                RequirementRelation.builder()
                        .project(clarification.getProject())
                        .sourceNodeId(decision.getId())
                        .sourceNodeType("DECISION")
                        .targetNodeId(clarification.getId())
                        .targetNodeType("CLARIFICATION")
                        .relationType(RelationType.DERIVED_FROM)
                        .reason(
                                "Decision recorded in response to this clarification."
                        )
                        .build()
        );

        briefVersioningService.createNextMajorVersion(
                clarification.getProject(),
                "Decision recorded for clarification: "
                        + clarification.getQuestion()
        );

        return DecisionResponseDTO.builder()
                .id(decision.getId())
                .projectId(projectId)
                .clarificationId(clarificationId)
                .decisionText(decision.getDecisionText())
                .approvalStatus(decision.getApprovalStatus())
                .createdAt(decision.getCreatedAt())
                .build();
    }

    private RequirementResponseDTO updateRequirementApproval(
            UUID projectId,
            UUID requirementId,
            ApprovalStatus approvalStatus) {

        requireProjectForUpdate(projectId);

        Requirement requirement = requireRequirement(
                projectId, requirementId
        );

        if (requirement.getApprovalStatus() != approvalStatus) {
            List<ScopeChange> acceptedScopeChanges = approvalStatus == ApprovalStatus.APPROVED
                    ? scopeChangeRepository.findByResultingRequirementIdAndRequirementReviewStatusIn(
                            requirement.getId(), List.of(ApprovalStatus.PENDING, ApprovalStatus.REJECTED))
                            .stream()
                            .filter(change -> change.getReviewStatus() == ScopeChangeReviewStatus.ACCEPTED)
                            .toList()
                    : List.of();

            preserveApprovedContent(requirement);

            requirement.setApprovalStatus(approvalStatus);

            if (approvalStatus == ApprovalStatus.APPROVED) {
                requirement.setApprovedTitle(requirement.getTitle());
                requirement.setApprovedDescription(
                        requirement.getDescription()
                );

                activateScopeChangeEvidence(requirement);
            } else {
                rejectScopeChangeEvidence(requirement);
            }

            requirementRepository.save(requirement);

            if (approvalStatus == ApprovalStatus.APPROVED) {
                if (!acceptedScopeChanges.isEmpty()) {
                    briefVersioningService.createNextMinorVersion(
                            requirement.getProject(),
                            "Scope change approved: " + requirement.getTitle());
                    adversarialStalenessService.markProjectStale(projectId,
                            "An approved scope change modified the brief.");
                } else {
                    briefVersioningService.createNextMajorVersion(
                            requirement.getProject(),
                            "Requirement approved: " + requirement.getTitle());
                }
            }
        }

        return toRequirementResponse(requirement, projectId);
    }

    private void preserveApprovedContent(Requirement requirement) {

        if (requirement.getApprovedTitle() == null
                && requirement.getApprovalStatus()
                == ApprovalStatus.APPROVED) {

            requirement.setApprovedTitle(requirement.getTitle());
            requirement.setApprovedDescription(
                    requirement.getDescription()
            );
        }
    }

    private void activateScopeChangeEvidence(Requirement requirement) {

        for (ScopeChange change : scopeChangeRepository
                .findByResultingRequirementIdAndRequirementReviewStatusIn(
                        requirement.getId(),
                        List.of(
                                ApprovalStatus.PENDING,
                                ApprovalStatus.REJECTED
                        )
                )) {

            change.setRequirementReviewStatus(ApprovalStatus.APPROVED);
            scopeChangeRepository.save(change);

            List<Evidence> evidence =
                    evidenceRepository.findByScopeChangeId(change.getId());

            evidence.stream()
                    .filter(item ->
                            requirement.getId().equals(
                                    item.getRequirement() == null
                                            ? null
                                            : item.getRequirement().getId()
                            )
                                    && (
                                    item.getLifecycleStatus()
                                            == EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW
                                            || item.getLifecycleStatus()
                                            == EvidenceLifecycleStatus.PROPOSAL
                            )
                    )
                    .forEach(item -> {
                        item.setLifecycleStatus(
                                EvidenceLifecycleStatus.ACTIVE
                        );

                        relationRepository.save(
                                RequirementRelation.builder()
                                        .project(requirement.getProject())
                                        .sourceNodeId(requirement.getId())
                                        .sourceNodeType("REQUIREMENT")
                                        .targetNodeId(item.getId())
                                        .targetNodeType("EVIDENCE")
                                        .relationType(RelationType.EXTRACTED_FROM)
                                        .reason(
                                                "Evidence supports the approved requirement state."
                                        )
                                        .build()
                        );
                    });

            evidenceRepository.saveAll(evidence);
        }
    }

    private void rejectScopeChangeEvidence(Requirement requirement) {

        for (ScopeChange change : scopeChangeRepository
                .findByResultingRequirementIdAndRequirementReviewStatus(
                        requirement.getId(), ApprovalStatus.PENDING
                )) {

            change.setRequirementReviewStatus(ApprovalStatus.REJECTED);
            scopeChangeRepository.save(change);

            List<Evidence> evidence =
                    evidenceRepository.findByScopeChangeId(change.getId());

            evidence.stream()
                    .filter(item ->
                            requirement.getId().equals(
                                    item.getRequirement() == null
                                            ? null
                                            : item.getRequirement().getId()
                            )
                                    && item.getLifecycleStatus()
                                    == EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW
                    )
                    .forEach(item ->
                            item.setLifecycleStatus(
                                    EvidenceLifecycleStatus.PROPOSAL
                            )
                    );

            evidenceRepository.saveAll(evidence);
        }
    }

    private Project requireProjectForUpdate(UUID projectId) {

        return projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> projectNotFound(projectId));
    }

    private void requireCurrentVersion(UUID projectId, Integer expectedVersionNumber) {
        if (expectedVersionNumber == null
                || expectedVersionNumber != briefVersioningService.latestVersionNumber(projectId)) {
            throw new ResourceConflictException(
                    "This project changed since it was opened. Refresh the brief and retry your edit.");
        }
    }

    private Requirement requireRequirement(
            UUID projectId, UUID requirementId) {

        Requirement requirement = requirementRepository
                .findById(requirementId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Requirement " + requirementId + " was not found"
                ));

        if (!projectId.equals(requirement.getProject().getId())) {
            throw new ResourceNotFoundException(
                    "Requirement " + requirementId + " was not found"
            );
        }

        return requirement;
    }

    private Clarification requireClarification(
            UUID projectId, UUID clarificationId) {

        Clarification clarification = clarificationRepository
                .findById(clarificationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Clarification " + clarificationId + " was not found"
                ));

        if (!projectId.equals(clarification.getProject().getId())) {
            throw new ResourceNotFoundException(
                    "Clarification " + clarificationId + " was not found"
            );
        }

        return clarification;
    }

    private ResourceNotFoundException projectNotFound(UUID projectId) {

        return new ResourceNotFoundException(
                "Project " + projectId + " was not found"
        );
    }

    private RequirementResponseDTO toRequirementResponse(
            Requirement requirement, UUID projectId) {

        return RequirementResponseDTO.builder()
                .id(requirement.getId())
                .projectId(projectId)
                .title(requirement.getTitle())
                .description(requirement.getDescription())
                .status(requirement.getStatus())
                .approvalStatus(requirement.getApprovalStatus())
                .sourceText(requirement.getSourceText())
                .approvedTitle(requirement.getApprovedTitle())
                .approvedDescription(requirement.getApprovedDescription())
                .active(requirement.isActive())
                .createdAt(requirement.getCreatedAt())
                .build();
    }

    private ClarificationResponseDTO toClarificationResponse(
            Clarification clarification, UUID projectId) {

        return ClarificationResponseDTO.builder()
                .id(clarification.getId())
                .projectId(projectId)
                .requirementId(
                        clarification.getRequirement() == null
                                ? null
                                : clarification.getRequirement().getId()
                )
                .question(clarification.getQuestion())
                .answer(clarification.getAnswer())
                .status(clarification.getStatus())
                .context(clarification.getContext())
                .createdAt(clarification.getCreatedAt())
                .build();
    }
}
