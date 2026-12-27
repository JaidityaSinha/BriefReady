package com.briefready.backend.repository;
import com.briefready.backend.entity.AdversarialAnalystExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface AdversarialAnalystExecutionRepository extends JpaRepository<AdversarialAnalystExecution, UUID> {
    List<AdversarialAnalystExecution> findByRunIdOrderByAnalystAsc(UUID runId);
    Optional<AdversarialAnalystExecution> findByRunIdAndAnalyst(UUID runId, String analyst);
}
