package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectAuditEvent;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.enums.InvitationStatus;
import com.briefready.backend.enums.OwnershipTransferStatus;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.ProjectRoleAccessDeniedException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import com.briefready.backend.util.UtcDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProjectDeletionService {

    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final ProjectInvitationRepository invitationRepository;
    private final OwnershipTransferRepository transferRepository;
    private final ProjectAuditEventRepository auditRepository;

    public ProjectDeletionService(
            ProjectRepository projectRepository,
            ProjectMembershipRepository membershipRepository,
            ProjectInvitationRepository invitationRepository,
            OwnershipTransferRepository transferRepository,
            ProjectAuditEventRepository auditRepository) {
        this.projectRepository = projectRepository;
        this.membershipRepository = membershipRepository;
        this.invitationRepository = invitationRepository;
        this.transferRepository = transferRepository;
        this.auditRepository = auditRepository;
    }

    @Transactional
    public void deleteProject(UUID projectId, UUID actorUserId) {
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project not found: " + projectId));
        ProjectMembership owner = membershipRepository
                .findByProjectIdAndUserIdAndActiveTrue(projectId, actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"));
        if (owner.getRole() != ProjectRole.OWNER) {
            String message = switch (owner.getRole()) {
                case VIEWER -> "Your Viewer role allows you to view this project but not delete it.";
                case PROJECT_MANAGER -> "Your Project Manager role does not have permission to delete this project; only the project owner can.";
                case DEVELOPER -> "Your Developer role does not have permission to delete this project.";
                case OWNER -> "Only the project owner can delete this project.";
            };
            throw new ProjectRoleAccessDeniedException(message);
        }

        var deletedAt = UtcDateTime.now();
        project.setDeletedAt(deletedAt);
        membershipRepository.findByProjectId(projectId).stream()
                .filter(ProjectMembership::isActive)
                .forEach(membership -> {
                    membership.setActive(false);
                    membership.setRemovedAt(deletedAt);
                });
        invitationRepository.findByProjectIdAndStatus(projectId, InvitationStatus.PENDING)
                .forEach(invitation -> {
                    invitation.setStatus(InvitationStatus.REVOKED);
                    invitation.setRevokedAt(deletedAt);
                });
        transferRepository.findByProjectIdAndStatus(projectId, OwnershipTransferStatus.PENDING)
                .forEach(transfer -> {
                    transfer.setStatus(OwnershipTransferStatus.REVOKED);
                    transfer.setRevokedAt(deletedAt);
                });
        auditRepository.save(ProjectAuditEvent.builder()
                .project(project)
                .actor(owner.getUser())
                .eventType("PROJECT_DELETED")
                .details("Project archived by its Owner.")
                .createdAt(deletedAt)
                .build());
    }
}
