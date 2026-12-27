package com.briefready.backend.service;

import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
        return membershipRepository.findByUserIdAndActiveTrue(userId).stream()
                .map(membership -> membership.getProject().getId())
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public void requireMember(AuthenticatedUser user, UUID projectId) {
        membership(user, projectId);
    }

    @Transactional(readOnly = true)
    public void requireOwner(AuthenticatedUser user, UUID projectId) {
        requireRole(user, projectId, ProjectRole.OWNER);
    }

    @Transactional(readOnly = true)
    public void requireManager(AuthenticatedUser user, UUID projectId) {
        requireAnyRole(
                user, projectId, ProjectRole.OWNER, ProjectRole.PROJECT_MANAGER
        );
    }

    @Transactional(readOnly = true)
    public void requireParticipant(AuthenticatedUser user, UUID projectId) {
        requireAnyRole(
                user,
                projectId,
                ProjectRole.OWNER,
                ProjectRole.PROJECT_MANAGER,
                ProjectRole.DEVELOPER
        );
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
            throw new AccessDeniedException("This project role cannot edit requirements.");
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

    private void requireRole(
            AuthenticatedUser user, UUID projectId, ProjectRole role) {
        if (membership(user, projectId).getRole() != role) {
            throw new AccessDeniedException("This project role is not permitted.");
        }
    }

    private void requireAnyRole(
            AuthenticatedUser user, UUID projectId, ProjectRole... roles) {
        ProjectRole actualRole = membership(user, projectId).getRole();
        for (ProjectRole role : roles) {
            if (actualRole == role) {
                return;
            }
        }
        throw new AccessDeniedException("This project role is not permitted.");
    }

    private ProjectMembership membership(
            AuthenticatedUser user, UUID projectId) {
        return membershipRepository
                .findByProjectIdAndUserIdAndActiveTrue(projectId, user.id())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Project " + projectId + " was not found"
                ));
    }
}
