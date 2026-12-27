package com.briefready.backend.repository;
import com.briefready.backend.entity.AdversarialFindingReviewEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface AdversarialFindingReviewEventRepository extends JpaRepository<AdversarialFindingReviewEvent, UUID> {
    List<AdversarialFindingReviewEvent> findByFindingIdOrderByCreatedAtAsc(UUID findingId);
}
