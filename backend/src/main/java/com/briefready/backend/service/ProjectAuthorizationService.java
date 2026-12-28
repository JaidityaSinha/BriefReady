package com.briefready.backend.service;

import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.ProjectRoleAccessDeniedException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
public class ProjectAuthorizationService {

    private final ProjectMembershipRepository membershipRepository;
    private final RequirementRepository requirementRepository;

    public ProjectAuthorizationService(
            ProjectMembershipRepository membershipRepository,
            RequirementRepository requirementRepository) {
        this.membershipRepository = membershipRepository;
        this.requirementRepository = requirementRepository;
    }

    @Transactional(readOnly = true)
    public Set<UUID> accessibleProjectIds(UUID userId) {
        return Set.copyOf(membershipRepository.findAccessibleProjectIdsByUserId(userId));
    }

    @Transactional(readOnly = true)
    public void requireMember(AuthenticatedUser user, UUID projectId) {
        membership(user, projectId);
    }

    @Transactional(readOnly = true)
    public void requireOwner(AuthenticatedUser user, UUID projectId) {
        ProjectRole actualRole = membership(user, projectId).getRole();
        if (actualRole != ProjectRole.OWNER) {
            throw new ProjectRoleAccessDeniedException(switch (actualRole) {
                case VIEWER -> "Your Viewer role allows you to view this project but not manage ownership.";
                case PROJECT_MANAGER -> "Your Project Manager role does not allow you to change project ownership.";
                case DEVELOPER -> "Your Developer role does not have permission to manage project ownership.";
                case OWNER -> "Only the project owner can perform this action.";
            });
        }
    }

    @Transactional(readOnly = true)
    public void requireManager(AuthenticatedUser user, UUID projectId) {
        requireAnyRole(user, projectId, "manage project members, invitations, and approvals",
                ProjectRole.OWNER, ProjectRole.PROJECT_MANAGER);
    }

    @Transactional(readOnly = true)
    public void requireParticipant(AuthenticatedUser user, UUID projectId) {
        requireAnyRole(user, projectId, "perform this project operation",
                ProjectRole.OWNER, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
    }

    @Transactional(readOnly = true)
    public void requireRequirementEditor(
            AuthenticatedUser user, UUID projectId, UUID requirementId) {
        ProjectMembership membership = membership(user, projectId);
        if (membership.getRole() == ProjectRole.OWNER
                || membership.getRole() == ProjectRole.PROJECT_MANAGER) {
            return;
        }
        if (membership.getRole() != ProjectRole.DEVELOPER) {
            throw new ProjectRoleAccessDeniedException(
                    "Your Viewer role allows you to view this project but not modify it.");
        }
        var requirement = requirementRepository.findById(requirementId)
                .filter(item -> item.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Requirement " + requirementId + " was not found"
                ));
        if (!requirement.isActive()) {
            throw new ResourceNotFoundException(
                    "Requirement " + requirementId + " was not found"
            );
        }
        // Updating an approved requirement through the existing workflow preserves
        // its approved snapshot and returns the edited version to PENDING review.
        if (requirement.getApprovalStatus() == ApprovalStatus.APPROVED) {
            return;
        }
    }

    private void requireAnyRole(
            AuthenticatedUser user, UUID projectId, String permission, ProjectRole... roles) {
        ProjectRole actualRole = membership(user, projectId).getRole();
        for (ProjectRole role : roles) {
            if (actualRole == role) {
                return;
            }
        }
        String roleName = roleName(actualRole);
        String message = actualRole == ProjectRole.VIEWER
                ? "Your Viewer role allows you to view this project but not " + permission + "."
                : "Your " + roleName + " role does not have permission to " + permission + ".";
        throw new ProjectRoleAccessDeniedException(message);
    }

    private String roleName(ProjectRole role) {
        return switch (role) {
            case OWNER -> "Owner";
            case PROJECT_MANAGER -> "Project Manager";
            case DEVELOPER -> "Developer";
            case VIEWER -> "Viewer";
        };
    }

    private ProjectMembership membership(
            AuthenticatedUser user, UUID projectId) {
        ProjectMembership membership = membershipRepository
                .findByProjectIdAndUserIdAndActiveTrue(projectId, user.id())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"
                ));
        if (membership.getProject().getDeletedAt() != null) {
            throw new ResourceNotFoundException("Project " + projectId + " was not found");
        }
        return membership;
    }
}
