package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.dto.response.EvidenceResponseDTO;
import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.InvalidAiResponseException;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ScopeChangePersistenceService {

    private final ProjectRepository projectRepository;
    private final ScopeChangeRepository scopeChangeRepository;
    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final RequirementRelationRepository relationRepository;
    private final BriefVersioningService briefVersioningService;
    private final EvidenceValidationService evidenceValidationService;
    private final ObjectMapper objectMapper;
    private final UserAccountRepository userRepository;
    private final AdversarialStalenessService adversarialStalenessService;

    public ScopeChangePersistenceService(
            ProjectRepository projectRepository,
            ScopeChangeRepository scopeChangeRepository,
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            RequirementRelationRepository relationRepository,
            BriefVersioningService briefVersioningService,
            EvidenceValidationService evidenceValidationService,
            ObjectMapper objectMapper,
            UserAccountRepository userRepository,
            AdversarialStalenessService adversarialStalenessService) {

        this.projectRepository = projectRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.relationRepository = relationRepository;
        this.briefVersioningService = briefVersioningService;
        this.evidenceValidationService = evidenceValidationService;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.adversarialStalenessService = adversarialStalenessService;
    }

    @Transactional
    public List<ScopeChangeResponseDTO> persistPendingChanges(
            UUID projectId,
            String newClientRequest,
            List<ScopeDriftChangeDTO> aiChanges,
            Map<UUID, Requirement> approvedRequirements) {

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"
                ));

        for (ScopeDriftChangeDTO aiChange : aiChanges) {
            validateEvidence(newClientRequest, aiChange.getEvidence());
        }

        List<ScopeChangeResponseDTO> responses = new ArrayList<>();

        for (ScopeDriftChangeDTO aiChange : aiChanges) {

            List<UUID> affectedIds = aiChange
                    .getAffectedRequirementIds()
                    .stream()
                    .map(UUID::fromString)
                    .toList();

            String originalText = affectedIds.stream()
                    .map(approvedRequirements::get)
                    .map(requirement ->
                            approvedTitle(requirement)
                                    + (
                                    approvedDescription(requirement) == null
                                            || approvedDescription(requirement).isBlank()
                                            ? ""
                                            : "\n" + approvedDescription(requirement)
                            )
                    )
                    .collect(Collectors.joining("\n\n"));

            ScopeChangeType changeType =
                    ScopeChangeType.valueOf(aiChange.getChangeType());
            ScopeChangeType aiSuggestedType = aiChange.getAiSuggestedType() == null
                    ? changeType : ScopeChangeType.valueOf(aiChange.getAiSuggestedType());

            String proposedText =
                    changeType == ScopeChangeType.REMOVED
                            ? null
                            : aiChange.getTitle()
                            + "\n" + aiChange.getDescription();

            ScopeChange change = scopeChangeRepository.save(
                    ScopeChange.builder()
                            .project(project)
                            .changeType(changeType)
                            .aiSuggestedType(aiSuggestedType)
                            .aiConfidence(aiChange.getConfidence())
                            .title(aiChange.getTitle())
                            .description(aiChange.getDescription())
                            .affectedRequirementIds(
                                    serializeAffectedIds(affectedIds)
                            )
                            .aiAffectedRequirementIds(serializeAffectedIds(affectedIds))
                            .impact(
                                    ScopeImpact.valueOf(aiChange.getImpact())
                            )
                            .originalText(
                                    originalText.isBlank()
                                            ? null : originalText
                            )
                            .proposedText(proposedText)
                            .newClientRequest(newClientRequest)
                            .reason(aiChange.getReason())
                            .reviewStatus(ScopeChangeReviewStatus.PENDING)
                            .build()
            );

            for (UUID affectedId : affectedIds) {
                addChangeRequirementRelation(
                        change,
                        approvedRequirements.get(affectedId)
                );
            }

            for (EvidenceDTO item : aiChange.getEvidence()) {

                Evidence evidence = evidenceRepository.save(
                        Evidence.builder()
                                .project(project)
                                .scopeChange(change)
                                .sourceText(item.getText())
                                .startOffset(item.getStartOffset())
                                .endOffset(item.getEndOffset())
                                .lifecycleStatus(
                                        EvidenceLifecycleStatus.PROPOSAL
                                )
                                .build()
                );

                relationRepository.save(
                        RequirementRelation.builder()
                                .project(project)
                                .sourceNodeId(evidence.getId())
                                .sourceNodeType("EVIDENCE")
                                .targetNodeId(change.getId())
                                .targetNodeType("SCOPE_CHANGE")
                                .relationType(RelationType.EXTRACTED_FROM)
                                .reason(
                                        "Evidence is quoted from this subsequent client request."
                                )
                                .build()
                );
            }

            responses.add(toResponse(change));
        }

        return responses;
    }

    @Transactional(readOnly = true)
    public List<ScopeChangeResponseDTO> getProjectChanges(UUID projectId) {

        ensureProjectExists(projectId);

        return scopeChangeRepository
                .findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ScopeChangeResponseDTO applyChange(
            UUID projectId, UUID changeId, boolean confirmed) {

        lockProject(projectId);

        ScopeChange change = requireChangeForUpdate(
                projectId, changeId
        );

        if (change.getReviewStatus() == ScopeChangeReviewStatus.ACCEPTED) {
            return toResponse(change);
        }

        if (change.getChangeType() == ScopeChangeType.NEEDS_CLARIFICATION) {
            throw new ResourceConflictException(
                    "Resolve the scope classification before accepting this proposal"
            );
        }

        if (change.getReviewStatus() != ScopeChangeReviewStatus.PENDING) {
            throw new ResourceConflictException(
                    "A rejected scope change cannot be incorporated"
            );
        }

        if (change.getChangeType() == ScopeChangeType.CONFLICTING
                && !confirmed) {

            throw new ResourceConflictException(
                    "Explicit confirmation is required to incorporate a conflicting change"
            );
        }

        List<UUID> affectedIds = readAffectedIds(
                change.getAffectedRequirementIds()
        );

        Requirement resultingRequirement = null;

        if (change.getChangeType() == ScopeChangeType.NEW) {

            Project project = change.getProject();

            resultingRequirement = requirementRepository.save(
                    Requirement.builder()
                            .project(project)
                            .title(change.getTitle().trim())
                            .description(change.getDescription())
                            .status(RequirementStatus.INFERRED)
                            .approvalStatus(ApprovalStatus.PENDING)
                            .active(true)
                            .build()
            );

            change.setRequirementReviewStatus(ApprovalStatus.PENDING);

            attachPendingEvidence(change, resultingRequirement);

        } else {

            if (affectedIds.size() != 1) {
                throw new ResourceConflictException(
                        "This scope change does not identify exactly one requirement"
                );
            }

            UUID requirementId = affectedIds.get(0);

            resultingRequirement = requirementRepository
                    .findByIdAndProjectIdForUpdate(
                            requirementId, projectId
                    )
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Affected requirement " + requirementId
                                    + " was not found"
                    ));

            if (!resultingRequirement.isActive()
                    || (
                    resultingRequirement.getApprovalStatus()
                            != ApprovalStatus.APPROVED
                            && !(
                            resultingRequirement.getApprovalStatus()
                                    == ApprovalStatus.REJECTED
                                    && resultingRequirement.getApprovedTitle()
                                    != null
                    )
            )) {

                throw new ResourceConflictException(
                        "The affected requirement is no longer approved and active"
                );
            }

            String approvedText = approvedTitle(resultingRequirement)
                    + (
                    approvedDescription(resultingRequirement) == null
                            || approvedDescription(resultingRequirement).isBlank()
                            ? ""
                            : "\n" + approvedDescription(resultingRequirement)
            );

            if (!approvedText.equals(change.getOriginalText())) {
                throw new ResourceConflictException(
                        "The affected requirement changed after this proposal was analyzed"
                );
            }

            preserveApprovedContent(resultingRequirement);

            if (change.getChangeType() != ScopeChangeType.REMOVED) {

                resultingRequirement.setTitle(change.getTitle().trim());
                resultingRequirement.setDescription(change.getDescription());
                resultingRequirement.setApprovalStatus(ApprovalStatus.PENDING);

                requirementRepository.save(resultingRequirement);

                change.setRequirementReviewStatus(ApprovalStatus.PENDING);

                attachPendingEvidence(change, resultingRequirement);

            } else {

                change.setRemovalReviewStatus(
                        ScopeRemovalReviewStatus.PENDING
                );

                requirementRepository.save(resultingRequirement);
            }
        }

        change.setResultingRequirement(resultingRequirement);
        change.setReviewStatus(ScopeChangeReviewStatus.ACCEPTED);
        change.setReviewedAt(UtcDateTime.now());

        scopeChangeRepository.save(change);

        if (change.getChangeType() == ScopeChangeType.NEW) {
            addChangeRequirementRelation(change, resultingRequirement);
        }

        briefVersioningService.createNextMinorVersion(
                change.getProject(),
                "Scope change incorporated: " + change.getTitle()
        );
        adversarialStalenessService.markProjectStale(projectId,
                "A scope change was approved.");

        return toResponse(change);
    }

    @Transactional
    public ScopeChangeResponseDTO resolveClassification(
            UUID projectId,
            UUID changeId,
            ScopeChangeType chosenType,
            List<UUID> chosenRequirementIds,
            AuthenticatedUser actor) {

        lockProject(projectId);
        ScopeChange change = requireChangeForUpdate(projectId, changeId);
        if (change.getReviewStatus() != ScopeChangeReviewStatus.PENDING
                || change.getChangeType() != ScopeChangeType.NEEDS_CLARIFICATION) {
            throw new ResourceConflictException(
                    "Only a pending clarification proposal can be resolved"
            );
        }
        if (chosenType == null || chosenType == ScopeChangeType.NEEDS_CLARIFICATION) {
            throw new ResourceConflictException("Choose a resolved classification.");
        }
        List<UUID> ids = chosenRequirementIds == null ? List.of() : chosenRequirementIds;
        if ((chosenType == ScopeChangeType.NEW && !ids.isEmpty())
                || (chosenType != ScopeChangeType.NEW && ids.isEmpty())
                || new HashSet<>(ids).size() != ids.size()) {
            throw new ResourceConflictException(
                    "The selected requirement IDs do not fit the chosen classification"
            );
        }
        for (UUID id : ids) {
            Requirement requirement = requirementRepository
                    .findByIdAndProjectIdForUpdate(id, projectId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Selected requirement " + id + " was not found"
                    ));
            if (!requirement.isActive()
                    || (requirement.getApprovalStatus() != ApprovalStatus.APPROVED
                    && requirement.getApprovedTitle() == null)) {
                throw new ResourceConflictException(
                        "Selected requirements must be active in the accepted brief"
                );
            }
        }
        if (chosenType == ScopeChangeType.REMOVED && !hasExplicitRemovalEvidence(change)) {
            throw new ResourceConflictException(
                    "A removal classification needs explicit withdrawal evidence"
            );
        }
        change.setChangeType(chosenType);
        change.setAffectedRequirementIds(serializeAffectedIds(ids));
        change.setClassificationResolvedBy(userRepository.findById(actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("User was not found")));
        change.setClassificationResolvedAt(UtcDateTime.now());
        scopeChangeRepository.save(change);
        return toResponse(change);
    }

    private boolean hasExplicitRemovalEvidence(ScopeChange change) {
        return evidenceRepository.findByScopeChangeId(change.getId()).stream()
                .map(Evidence::getSourceText)
                .filter(Objects::nonNull)
                .map(text -> text.toLowerCase(Locale.ROOT))
                .anyMatch(text -> text.matches("(?s).*(remove|delete|withdraw|drop|discontinue|eliminate|retire|no longer need|no longer want|no longer support|stop supporting|stop using|do not use|don't use).*"));
    }

    @Transactional
    public ScopeChangeResponseDTO rejectChange(
            UUID projectId, UUID changeId) {

        lockProject(projectId);

        ScopeChange change = requireChangeForUpdate(
                projectId, changeId
        );

        if (change.getReviewStatus() == ScopeChangeReviewStatus.REJECTED) {
            return toResponse(change);
        }

        if (change.getReviewStatus() != ScopeChangeReviewStatus.PENDING) {
            throw new ResourceConflictException(
                    "An incorporated scope change cannot be rejected as a proposal"
            );
        }

        change.setReviewStatus(ScopeChangeReviewStatus.REJECTED);
        change.setReviewedAt(UtcDateTime.now());

        scopeChangeRepository.save(change);

        briefVersioningService.createNextMinorVersion(
                change.getProject(),
                "Scope change rejected: " + change.getTitle()
        );

        return toResponse(change);
    }

    @Transactional
    public ScopeChangeResponseDTO reviewRemovalProposal(
            UUID projectId,
            UUID changeId,
            ScopeRemovalReviewStatus decision) {

        lockProject(projectId);

        ScopeChange change = requireChangeForUpdate(
                projectId, changeId
        );

        if (change.getChangeType() != ScopeChangeType.REMOVED
                || change.getReviewStatus() != ScopeChangeReviewStatus.ACCEPTED
                || change.getResultingRequirement() == null) {

            throw new ResourceConflictException(
                    "This is not an incorporated removal proposal"
            );
        }

        if (change.getRemovalReviewStatus() == decision) {
            return toResponse(change);
        }

        if (change.getRemovalReviewStatus()
                != ScopeRemovalReviewStatus.PENDING) {

            throw new ResourceConflictException(
                    "The removal proposal has already received a different decision"
            );
        }

        Requirement requirement = requirementRepository
                .findByIdAndProjectIdForUpdate(
                        change.getResultingRequirement().getId(),
                        projectId
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Affected requirement was not found"
                ));

        if (decision == ScopeRemovalReviewStatus.APPROVED) {
            requirement.setActive(false);
            requirementRepository.save(requirement);
        }

        change.setRemovalReviewStatus(decision);
        change.setRemovalReviewedAt(UtcDateTime.now());

        scopeChangeRepository.save(change);

        briefVersioningService.createNextMinorVersion(
                change.getProject(),
                "Removal proposal " + decision.name().toLowerCase()
                        + ": " + requirement.getTitle()
        );
        if (decision == ScopeRemovalReviewStatus.APPROVED) {
            adversarialStalenessService.markProjectStale(projectId,
                    "An approved requirement was removed through Scope Drift.");
        }

        return toResponse(change);
    }

    @Transactional(readOnly = true)
    public ScopeChangeResponseDTO getChange(
            UUID projectId, UUID changeId) {

        return toResponse(
                scopeChangeRepository
                        .findByIdAndProjectId(changeId, projectId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Scope change " + changeId + " was not found"
                        ))
        );
    }

    private void attachPendingEvidence(
            ScopeChange change, Requirement requirement) {

        List<Evidence> evidence =
                evidenceRepository.findByScopeChangeId(change.getId());

        for (Evidence item : evidence) {
            item.setRequirement(requirement);
            item.setLifecycleStatus(
                    EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW
            );

            evidenceRepository.save(item);
        }
    }

    private void addChangeRequirementRelation(
            ScopeChange change, Requirement requirement) {

        relationRepository.save(
                RequirementRelation.builder()
                        .project(change.getProject())
                        .sourceNodeId(change.getId())
                        .sourceNodeType("SCOPE_CHANGE")
                        .targetNodeId(requirement.getId())
                        .targetNodeType("REQUIREMENT")
                        .relationType(
                                change.getChangeType() == ScopeChangeType.NEW
                                        ? RelationType.DERIVED_FROM
                                        : RelationType.SUPERSEDES
                        )
                        .reason(
                                "This requirement state was incorporated from the scope proposal."
                        )
                        .build()
        );
    }

    private ScopeChange requireChangeForUpdate(
            UUID projectId, UUID changeId) {

        return scopeChangeRepository
                .findByIdAndProjectIdForUpdate(changeId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Scope change " + changeId + " was not found"
                ));
    }

    private void lockProject(UUID projectId) {

        projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"
                ));
    }

    private void preserveApprovedContent(Requirement requirement) {

        if (requirement.getApprovedTitle() == null) {
            requirement.setApprovedTitle(requirement.getTitle());
            requirement.setApprovedDescription(
                    requirement.getDescription()
            );
        }
    }

    private String approvedTitle(Requirement requirement) {

        return requirement.getApprovedTitle() == null
                ? requirement.getTitle()
                : requirement.getApprovedTitle();
    }

    private String approvedDescription(Requirement requirement) {

        return requirement.getApprovedTitle() == null
                ? requirement.getDescription()
                : requirement.getApprovedDescription();
    }

    private void validateEvidence(
            String newClientRequest, List<EvidenceDTO> evidence) {

        if (evidence == null || evidence.isEmpty()
                || evidence.stream().anyMatch(
                item -> !evidenceValidationService
                        .isValid(newClientRequest, item)
        )) {

            throw new InvalidAiResponseException(
                    "AI returned invalid scope-change evidence"
            );
        }
    }

    private void ensureProjectExists(UUID projectId) {

        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException(
                    "Project " + projectId + " was not found"
            );
        }
    }

    private String serializeAffectedIds(List<UUID> affectedIds) {

        try {
            return objectMapper.writeValueAsString(affectedIds);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Could not serialize affected scope requirement IDs",
                    exception
            );
        }
    }

    private ScopeChangeResponseDTO toResponse(ScopeChange change) {

        List<EvidenceResponseDTO> evidence =
                evidenceRepository.findByScopeChangeId(change.getId())
                        .stream()
                        .map(item -> EvidenceResponseDTO.builder()
                                .id(item.getId())
                                .projectId(item.getProject().getId())
                                .requirementId(
                                        item.getRequirement() == null
                                                ? null
                                                : item.getRequirement().getId()
                                )
                                .scopeChangeId(change.getId())
                                .lifecycleStatus(item.getLifecycleStatus())
                                .sourceText(item.getSourceText())
                                .startOffset(item.getStartOffset())
                                .endOffset(item.getEndOffset())
                                .createdAt(item.getCreatedAt())
                                .build()
                        )
                        .toList();

        return ScopeChangeResponseDTO.builder()
                .id(change.getId())
                .projectId(change.getProject().getId())
                .changeType(change.getChangeType())
                .aiSuggestedType(change.getAiSuggestedType())
                .aiConfidence(change.getAiConfidence())
                .title(change.getTitle())
                .description(change.getDescription())
                .affectedRequirementIds(
                        readAffectedIds(change.getAffectedRequirementIds())
                )
                .aiAffectedRequirementIds(change.getAiAffectedRequirementIds() == null
                        ? readAffectedIds(change.getAffectedRequirementIds())
                        : readAffectedIds(change.getAiAffectedRequirementIds()))
                .impact(change.getImpact())
                .originalText(change.getOriginalText())
                .proposedText(change.getProposedText())
                .newClientRequest(change.getNewClientRequest())
                .reason(change.getReason())
                .reviewStatus(change.getReviewStatus())
                .resultingRequirementId(
                        change.getResultingRequirement() == null
                                ? null
                                : change.getResultingRequirement().getId()
                )
                .removalReviewStatus(change.getRemovalReviewStatus())
                .requirementReviewStatus(
                        change.getRequirementReviewStatus()
                )
                .evidence(evidence)
                .createdAt(change.getCreatedAt())
                .reviewedAt(change.getReviewedAt())
                .removalReviewedAt(change.getRemovalReviewedAt())
                .classificationResolvedByUserId(change.getClassificationResolvedBy() == null
                        ? null : change.getClassificationResolvedBy().getId())
                .classificationResolvedAt(change.getClassificationResolvedAt())
                .build();
    }

    private List<UUID> readAffectedIds(String serializedIds) {

        try {
            JsonNode ids = objectMapper.readTree(serializedIds);

            List<UUID> result = new ArrayList<>();

            for (JsonNode id : ids) {
                result.add(UUID.fromString(id.asString()));
            }

            return result;

        } catch (JacksonException | IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Stored scope change contains invalid requirement IDs",
                    exception
            );
        }
    }
}
