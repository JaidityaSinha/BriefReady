package com.briefready.backend.repository;

import com.briefready.backend.entity.AdversarialFinding;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.UUID;

public interface AdversarialFindingRepository extends JpaRepository<AdversarialFinding, UUID> {
    @EntityGraph(attributePaths = {"resolutionBriefVersion", "resolutionActor"})
    List<AdversarialFinding> findByRunIdOrderByCreatedAtAsc(UUID runId);
    @EntityGraph(attributePaths = {"resolutionBriefVersion", "resolutionActor"})
    List<AdversarialFinding> findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(UUID runId);
    java.util.Optional<AdversarialFinding> findByIdAndRunId(UUID findingId, UUID runId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select finding from AdversarialFinding finding where finding.id = :findingId and finding.run.id = :runId")
    java.util.Optional<AdversarialFinding> findByIdAndRunIdForUpdate(
            @Param("findingId") UUID findingId, @Param("runId") UUID runId);
    void deleteByRunProjectId(UUID projectId);
}
