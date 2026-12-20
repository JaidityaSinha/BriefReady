package com.briefready.backend.repository;

import com.briefready.backend.entity.Clarification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ClarificationRepository extends JpaRepository<Clarification, UUID> {
    List<Clarification> findByProjectId(UUID projectId);
}
