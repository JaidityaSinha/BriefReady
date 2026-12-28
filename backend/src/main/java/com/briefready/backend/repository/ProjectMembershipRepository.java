package com.briefready.backend.repository;

import com.briefready.backend.entity.ProjectMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query("select membership.project.id from ProjectMembership membership "
            + "where membership.user.id = :userId and membership.active = true "
            + "and membership.project.deletedAt is null")
    List<UUID> findAccessibleProjectIdsByUserId(@Param("userId") UUID userId);

    boolean existsByProjectIdAndActiveTrue(UUID projectId);

    boolean existsByProjectIdAndRoleAndActiveTrue(
            UUID projectId, com.briefready.backend.enums.ProjectRole role);

    List<ProjectMembership> findByProjectId(UUID projectId);

    void deleteByProjectId(UUID projectId);
}
