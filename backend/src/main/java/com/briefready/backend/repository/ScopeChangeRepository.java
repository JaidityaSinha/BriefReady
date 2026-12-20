package com.briefready.backend.repository;

import com.briefready.backend.entity.ScopeChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScopeChangeRepository extends JpaRepository<ScopeChange, UUID> {

    List<ScopeChange> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ScopeChange> findByIdAndProjectId(UUID id, UUID projectId);
}
