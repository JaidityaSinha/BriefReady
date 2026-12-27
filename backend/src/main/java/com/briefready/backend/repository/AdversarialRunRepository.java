package com.briefready.backend.repository;

import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.enums.AdversarialRunStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdversarialRunRepository extends JpaRepository<AdversarialRun, UUID> {
    boolean existsByProjectIdAndStatusIn(UUID projectId, Collection<AdversarialRunStatus> statuses);
    List<AdversarialRun> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    Optional<AdversarialRun> findByIdAndProjectId(UUID id, UUID projectId);
    void deleteByProjectId(UUID projectId);
}
