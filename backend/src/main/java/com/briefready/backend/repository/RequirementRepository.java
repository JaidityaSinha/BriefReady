package com.briefready.backend.repository;

import com.briefready.backend.entity.Requirement;
import com.briefready.backend.enums.ApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequirementRepository extends JpaRepository<Requirement, UUID> {
    List<Requirement> findByProjectId(UUID projectId);

    long countByProjectId(UUID projectId);

    long countByProjectIdAndApprovalStatus(
            UUID projectId, ApprovalStatus approvalStatus);
}
