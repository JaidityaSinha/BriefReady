package com.briefready.backend.repository;
import com.briefready.backend.entity.AdversarialFindingRelationship;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface AdversarialFindingRelationshipRepository extends JpaRepository<AdversarialFindingRelationship, UUID> {
    @EntityGraph(attributePaths = {"sourceFinding", "targetFinding"})
    List<AdversarialFindingRelationship> findBySourceFindingRunIdOrTargetFindingRunId(UUID sourceRunId, UUID targetRunId);
    boolean existsBySourceFindingIdAndTargetFindingId(UUID sourceFindingId, UUID targetFindingId);
}
