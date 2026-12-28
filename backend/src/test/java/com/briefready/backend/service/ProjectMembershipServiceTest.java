package com.briefready.backend.service;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectMembershipServiceTest {

    @Test
    void createsOwnerMembershipForProjectCreator() {
        UUID userId = UUID.randomUUID();
        Project project = Project.builder().id(UUID.randomUUID()).build();
        UserAccount user = UserAccount.builder()
                .id(userId).email("owner@example.com").build();
        UserAccountRepository users = mock(UserAccountRepository.class);
        ProjectMembershipRepository memberships =
                mock(ProjectMembershipRepository.class);
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(memberships.save(any(ProjectMembership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ProjectMembershipService service = new ProjectMembershipService(
                mock(ProjectRepository.class), memberships, users);

        ProjectMembership membership = service.createOwnerMembership(project, userId);

        assertSame(project, membership.getProject());
        assertSame(user, membership.getUser());
        assertEquals(ProjectRole.OWNER, membership.getRole());
        assertTrue(membership.isActive());
    }

    @Test
    void legacyBootstrapAssignsOnlyProjectsWithNoActiveMembership()
            throws Exception {
        Project unowned = Project.builder().id(UUID.randomUUID()).build();
        Project alreadyOwned = Project.builder().id(UUID.randomUUID()).build();
        UserAccount user = UserAccount.builder()
                .id(UUID.randomUUID()).email("owner@example.com").build();
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectMembershipRepository memberships =
                mock(ProjectMembershipRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(projects.findByDeletedAtIsNullOrderByUpdatedAtDesc())
                .thenReturn(List.of(unowned, alreadyOwned));
        when(users.findByEmail("owner@example.com"))
                .thenReturn(Optional.of(user));
        when(memberships.existsByProjectIdAndActiveTrue(unowned.getId()))
                .thenReturn(false);
        when(memberships.existsByProjectIdAndActiveTrue(alreadyOwned.getId()))
                .thenReturn(true);
        when(memberships.save(any(ProjectMembership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ProjectMembershipService service = new ProjectMembershipService(
                projects, memberships, users);

        int assigned = service.assignUnownedProjectsToOwner(" OWNER@EXAMPLE.COM ");

        assertEquals(1, assigned);
        verify(memberships).save(argThat(membership ->
                membership.getProject().equals(unowned)
                        && membership.getUser().equals(user)
                        && membership.getRole() == ProjectRole.OWNER));
        verify(memberships, never()).save(argThat(membership ->
                membership.getProject().equals(alreadyOwned)));
    }

    @Test
    void legacyBootstrapFailsWhenConfiguredOwnerDoesNotExist() {
        ProjectRepository projects = mock(ProjectRepository.class);
        when(projects.findByDeletedAtIsNullOrderByUpdatedAtDesc()).thenReturn(
                List.of(Project.builder().id(UUID.randomUUID()).build()));
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findByEmail("missing@example.com"))
                .thenReturn(Optional.empty());
        ProjectMembershipService service = new ProjectMembershipService(
                projects, mock(ProjectMembershipRepository.class), users);

        assertThrows(IllegalStateException.class,
                () -> service.assignUnownedProjectsToOwner("missing@example.com"));
    }
}
