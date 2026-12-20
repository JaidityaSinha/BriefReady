package com.briefready.backend.repository;

import com.briefready.backend.entity.Requirement;
import com.briefready.backend.enums.ApprovalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequirementRepository extends JpaRepository<Requirement, UUID> {
    List<Requirement> findByProjectId(UUID projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select requirement from Requirement requirement "
            + "where requirement.id = :requirementId "
            + "and requirement.project.id = :projectId")
    Optional<Requirement> findByIdAndProjectIdForUpdate(
            @Param("requirementId") UUID requirementId,
            @Param("projectId") UUID projectId);

    long countByProjectId(UUID projectId);

    long countByProjectIdAndActiveTrue(UUID projectId);

    long countByProjectIdAndActiveTrueAndApprovalStatus(
            UUID projectId, ApprovalStatus approvalStatus);

    long countByProjectIdAndApprovalStatus(
            UUID projectId, ApprovalStatus approvalStatus);
}
