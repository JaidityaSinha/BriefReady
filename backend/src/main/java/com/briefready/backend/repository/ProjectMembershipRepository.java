package com.briefready.backend.repository;

import com.briefready.backend.entity.ProjectMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMembershipRepository
        extends JpaRepository<ProjectMembership, UUID> {

    Optional<ProjectMembership> findByProjectIdAndUserIdAndActiveTrue(
            UUID projectId, UUID userId);

    Optional<ProjectMembership> findByProjectIdAndUserId(UUID projectId, UUID userId);

    List<ProjectMembership> findByProjectIdAndActiveTrueOrderByJoinedAtAsc(UUID projectId);

    List<ProjectMembership> findByUserIdAndActiveTrue(UUID userId);

    boolean existsByProjectIdAndActiveTrue(UUID projectId);

    boolean existsByProjectIdAndRoleAndActiveTrue(
            UUID projectId, com.briefready.backend.enums.ProjectRole role);

    List<ProjectMembership> findByProjectId(UUID projectId);

    void deleteByProjectId(UUID projectId);
}
