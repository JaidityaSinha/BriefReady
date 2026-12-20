package com.briefready.backend.repository;

import com.briefready.backend.entity.ScopeChange;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ApprovalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScopeChangeRepository extends JpaRepository<ScopeChange, UUID> {

    List<ScopeChange> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ScopeChange> findByIdAndProjectId(UUID id, UUID projectId);

    List<ScopeChange> findByResultingRequirementIdAndRequirementReviewStatus(
            UUID requirementId, ApprovalStatus reviewStatus);

    List<ScopeChange> findByResultingRequirementIdAndRequirementReviewStatusIn(
            UUID requirementId, List<ApprovalStatus> reviewStatuses);

    List<ScopeChange> findByResultingRequirementId(UUID requirementId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select change from ScopeChange change "
            + "where change.id = :changeId and change.project.id = :projectId")
    Optional<ScopeChange> findByIdAndProjectIdForUpdate(
            @Param("changeId") UUID changeId,
            @Param("projectId") UUID projectId);

    long countByProjectIdAndReviewStatus(
            UUID projectId, ScopeChangeReviewStatus reviewStatus);
}
