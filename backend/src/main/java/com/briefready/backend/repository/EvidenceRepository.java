package com.briefready.backend.repository;

import com.briefready.backend.entity.Evidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EvidenceRepository extends JpaRepository<Evidence, UUID> {
    List<Evidence> findByProjectId(UUID projectId);

    List<Evidence> findByScopeChangeId(UUID scopeChangeId);

    List<Evidence> findByRequirementId(UUID requirementId);
}
