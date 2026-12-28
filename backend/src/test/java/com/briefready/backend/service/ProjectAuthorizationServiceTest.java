package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.ProjectRoleAccessDeniedException;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.security.AuthenticatedUser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectAuthorizationServiceTest {

    @ParameterizedTest
    @EnumSource(value = ProjectRole.class, names = {"VIEWER", "PROJECT_MANAGER", "DEVELOPER"})
    void ownerOnlyDenialNamesAuthenticatedMembershipRole(ProjectRole role) {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(
                userId, "member@example.com", "Member", UUID.randomUUID());
        ProjectMembershipRepository memberships = mock(ProjectMembershipRepository.class);
        when(memberships.findByProjectIdAndUserIdAndActiveTrue(projectId, userId))
                .thenReturn(Optional.of(ProjectMembership.builder()
                        .project(Project.builder().id(projectId).build())
                        .role(role)
                        .active(true)
                        .build()));
        ProjectAuthorizationService authorization = new ProjectAuthorizationService(
                memberships, mock(RequirementRepository.class));

        ProjectRoleAccessDeniedException denied = assertThrows(
                ProjectRoleAccessDeniedException.class,
                () -> authorization.requireOwner(user, projectId));

        if (role == ProjectRole.VIEWER) {
            assertTrue(denied.getMessage().contains("Viewer role allows you to view"));
        } else if (role == ProjectRole.PROJECT_MANAGER) {
            assertTrue(denied.getMessage().contains("Project Manager role"));
        } else {
            assertTrue(denied.getMessage().contains("Developer role"));
        }
    }

    @org.junit.jupiter.api.Test
    void projectOwnerIsAllowedToPerformOwnerOnlyAction() {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(
                userId, "owner@example.com", "Owner", UUID.randomUUID());
        ProjectMembershipRepository memberships = mock(ProjectMembershipRepository.class);
        when(memberships.findByProjectIdAndUserIdAndActiveTrue(projectId, userId))
                .thenReturn(Optional.of(ProjectMembership.builder()
                        .project(Project.builder().id(projectId).build())
                        .role(ProjectRole.OWNER)
                        .active(true)
                        .build()));
        ProjectAuthorizationService authorization = new ProjectAuthorizationService(
                memberships, mock(RequirementRepository.class));

        assertDoesNotThrow(() -> authorization.requireOwner(user, projectId));
    }
}