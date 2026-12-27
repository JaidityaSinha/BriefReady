package com.briefready.backend.service;

import com.briefready.backend.dto.request.AiScopeDriftRequestDTO;
import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class ScopeDriftService {

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final ClarificationRepository clarificationRepository;
    private final DecisionRepository decisionRepository;
    private final AiServiceClient aiServiceClient;
    private final ScopeDriftIntegrityService integrityService;
    private final ScopeChangePersistenceService persistenceService;

    public ScopeDriftService(
            ProjectRepository projectRepository,
            RequirementRepository requirementRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            AiServiceClient aiServiceClient,
            ScopeDriftIntegrityService integrityService,
            ScopeChangePersistenceService persistenceService) {
        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.aiServiceClient = aiServiceClient;
        this.integrityService = integrityService;
        this.persistenceService = persistenceService;
    }

    public ScopeDriftAnalysisResponseDTO analyze(
            UUID projectId, String newClientRequest) {

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"));
        List<Requirement> approvedRequirements = requirementRepository
                .findByProjectId(projectId).stream()
                .filter(requirement -> requirement.isActive()
                        && (requirement.getApprovalStatus()
                        == ApprovalStatus.APPROVED
                        || requirement.getApprovedTitle() != null))
                .toList();
        if (approvedRequirements.isEmpty()) {
            throw new ResourceConflictException(
                    "Approve at least one requirement before analyzing scope drift");
        }

        Map<UUID, Requirement> approvedById = new LinkedHashMap<>();
        approvedRequirements.forEach(requirement ->
                approvedById.put(requirement.getId(), requirement));
        Set<UUID> approvedIds = approvedById.keySet();
        Map<String, Object> approvedBrief = buildApprovedBrief(
                project, approvedRequirements);

        ScopeDriftResponseDTO aiResponse = aiServiceClient.analyzeScopeDrift(
                AiScopeDriftRequestDTO.builder()
                        .approvedBrief(approvedBrief)
                        .newClientRequest(newClientRequest)
                        .build());
        integrityService.validate(aiResponse, approvedIds, newClientRequest);

        List<ScopeChangeResponseDTO> changes =
                persistenceService.persistPendingChanges(
                        projectId, newClientRequest, aiResponse.getChanges(),
                        approvedById);
        return ScopeDriftAnalysisResponseDTO.builder()
                .projectId(projectId)
                .changes(changes)
                .build();
    }

    private Map<String, Object> buildApprovedBrief(
            Project project, List<Requirement> approvedRequirements) {

        Map<String, Object> brief = new LinkedHashMap<>();
        brief.put("projectId", project.getId());
        brief.put("projectName", project.getName());
        brief.put("requirements", approvedRequirements.stream()
                .map(requirement -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", requirement.getId().toString());
                    item.put("title", requirement.getApprovedTitle() == null
                            ? requirement.getTitle()
                            : requirement.getApprovedTitle());
                    item.put("description",
                            requirement.getApprovedTitle() == null
                                    ? requirement.getDescription()
                                    : requirement.getApprovedDescription());
                    item.put("status", requirement.getStatus());
                    item.put("approvalStatus", requirement.getApprovedTitle() == null
                            ? requirement.getApprovalStatus()
                            : ApprovalStatus.APPROVED);
                    return item;
                })
                .toList());
        brief.put("clarifications", clarificationRepository
                .findByProjectId(project.getId()).stream()
                .filter(clarification -> clarification.getStatus()
                        == ClarificationStatus.RESOLVED)
                .map(clarification -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("question", clarification.getQuestion());
                    item.put("answer", clarification.getAnswer());
                    return item;
                })
                .toList());
        brief.put("decisions", decisionRepository.findByProjectId(project.getId())
                .stream()
                .filter(decision -> decision.getApprovalStatus()
                        == ApprovalStatus.APPROVED)
                .map(Decision::getDecisionText)
                .toList());
        return brief;
    }
}
