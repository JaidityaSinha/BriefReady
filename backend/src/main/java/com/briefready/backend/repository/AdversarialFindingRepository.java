package com.briefready.backend.repository;

import com.briefready.backend.entity.AdversarialFinding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdversarialFindingRepository extends JpaRepository<AdversarialFinding, UUID> {
    List<AdversarialFinding> findByRunIdOrderByCreatedAtAsc(UUID runId);
    void deleteByRunProjectId(UUID projectId);
}
