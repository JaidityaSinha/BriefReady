package com.briefready.backend.repository;
import com.briefready.backend.entity.AdversarialFindingReviewEvent;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface AdversarialFindingReviewEventRepository extends JpaRepository<AdversarialFindingReviewEvent, UUID> {
    @EntityGraph(attributePaths = {"actor", "briefVersion"})
    List<AdversarialFindingReviewEvent> findByFindingIdOrderByCreatedAtAsc(UUID findingId);

    @Query("select event from AdversarialFindingReviewEvent event "
            + "join fetch event.actor left join fetch event.briefVersion "
            + "join fetch event.finding finding where finding.run.id = :runId "
            + "order by event.createdAt asc, event.id asc")
    List<AdversarialFindingReviewEvent> findByRunIdWithDetailsOrderByCreatedAtAsc(@Param("runId") UUID runId);
}
