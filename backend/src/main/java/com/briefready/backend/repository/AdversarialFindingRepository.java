package com.briefready.backend.repository;

import com.briefready.backend.entity.AdversarialFinding;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdversarialFindingRepository extends JpaRepository<AdversarialFinding, UUID> {
    @EntityGraph(attributePaths = {"resolutionBriefVersion", "resolutionActor"})
    List<AdversarialFinding> findByRunIdOrderByCreatedAtAsc(UUID runId);
    @EntityGraph(attributePaths = {"resolutionBriefVersion", "resolutionActor"})
    List<AdversarialFinding> findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(UUID runId);
    java.util.Optional<AdversarialFinding> findByIdAndRunId(UUID findingId, UUID runId);
    void deleteByRunProjectId(UUID projectId);
}
