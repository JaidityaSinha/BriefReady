package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProjectDeletionService {

    private final ProjectRepository projectRepository;
    private final RequirementRepository requirementRepository;
    private final EvidenceRepository evidenceRepository;
    private final ClarificationRepository clarificationRepository;
    private final DecisionRepository decisionRepository;
    private final RequirementRelationRepository relationRepository;
    private final BriefVersionRepository briefVersionRepository;
    private final ScopeChangeRepository scopeChangeRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final ProjectInvitationRepository invitationRepository;
    private final OwnershipTransferRepository transferRepository;
    private final ProjectAuditEventRepository auditRepository;
    private final AdversarialFindingRepository adversarialFindingRepository;
    private final AdversarialRunRepository adversarialRunRepository;

    public ProjectDeletionService(
            ProjectRepository projectRepository,
            RequirementRepository requirementRepository,
            EvidenceRepository evidenceRepository,
            ClarificationRepository clarificationRepository,
            DecisionRepository decisionRepository,
            RequirementRelationRepository relationRepository,
            BriefVersionRepository briefVersionRepository,
            ScopeChangeRepository scopeChangeRepository,
            ProjectMembershipRepository membershipRepository,
            ProjectInvitationRepository invitationRepository,
            OwnershipTransferRepository transferRepository,
            ProjectAuditEventRepository auditRepository,
            AdversarialFindingRepository adversarialFindingRepository,
            AdversarialRunRepository adversarialRunRepository) {
        this.projectRepository = projectRepository;
        this.requirementRepository = requirementRepository;
        this.evidenceRepository = evidenceRepository;
        this.clarificationRepository = clarificationRepository;
        this.decisionRepository = decisionRepository;
        this.relationRepository = relationRepository;
        this.briefVersionRepository = briefVersionRepository;
        this.scopeChangeRepository = scopeChangeRepository;
        this.membershipRepository = membershipRepository;
        this.invitationRepository = invitationRepository;
        this.transferRepository = transferRepository;
        this.auditRepository = auditRepository;
        this.adversarialFindingRepository = adversarialFindingRepository;
        this.adversarialRunRepository = adversarialRunRepository;
    }

    @Transactional
    public void deleteProject(UUID projectId) {
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project not found: " + projectId));

        decisionRepository.deleteAll(
                decisionRepository.findByProjectId(projectId));
        evidenceRepository.deleteAll(
                evidenceRepository.findByProjectId(projectId));
        relationRepository.deleteAll(
                relationRepository.findByProjectId(projectId));
        briefVersionRepository.deleteAll(
                briefVersionRepository
                        .findByProjectIdOrderByVersionNumberDesc(projectId));
        clarificationRepository.deleteAll(
                clarificationRepository.findByProjectId(projectId));
        scopeChangeRepository.deleteAll(
                scopeChangeRepository
                        .findByProjectIdOrderByCreatedAtDesc(projectId));
        requirementRepository.deleteAll(
                requirementRepository.findByProjectId(projectId));
        invitationRepository.deleteByProjectId(projectId);
        transferRepository.deleteByProjectId(projectId);
        auditRepository.deleteByProjectId(projectId);
        adversarialFindingRepository.deleteByRunProjectId(projectId);
        adversarialRunRepository.deleteByProjectId(projectId);
        membershipRepository.deleteByProjectId(projectId);

        projectRepository.delete(project);
    }
}
