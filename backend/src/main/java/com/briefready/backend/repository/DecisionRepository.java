package com.briefready.backend.repository;

import com.briefready.backend.entity.Decision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DecisionRepository extends JpaRepository<Decision, UUID> {
    List<Decision> findByProjectId(UUID projectId);
}
