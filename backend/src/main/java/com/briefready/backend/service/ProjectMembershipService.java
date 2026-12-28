package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class ProjectMembershipService {

    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final UserAccountRepository userRepository;

    public ProjectMembershipService(
            ProjectRepository projectRepository,
            ProjectMembershipRepository membershipRepository,
            UserAccountRepository userRepository) {
        this.projectRepository = projectRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ProjectMembership createOwnerMembership(
            Project project, UUID ownerUserId) {
        UserAccount owner = userRepository.findById(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Creating account was not found"
                ));
        return membershipRepository.save(ProjectMembership.builder()
                .project(project)
                .user(owner)
                .role(ProjectRole.OWNER)
                .active(true)
                .build());
    }

    @Transactional
    public int assignUnownedProjectsToOwner(String ownerEmail) {
        String normalizedEmail = ownerEmail.trim().toLowerCase(Locale.ROOT);
        var projects = projectRepository.findByDeletedAtIsNullOrderByUpdatedAtDesc();
        if (projects.isEmpty()) {
            return 0;
        }
        UserAccount owner = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "LEGACY_PROJECT_OWNER_EMAIL must match an existing account"
                ));

        int assigned = 0;
        for (Project project : projects) {
            if (!membershipRepository.existsByProjectIdAndActiveTrue(
                    project.getId())) {
                membershipRepository.save(ProjectMembership.builder()
                        .project(project)
                        .user(owner)
                        .role(ProjectRole.OWNER)
                        .active(true)
                        .build());
                assigned++;
            }
        }
        return assigned;
    }
}
