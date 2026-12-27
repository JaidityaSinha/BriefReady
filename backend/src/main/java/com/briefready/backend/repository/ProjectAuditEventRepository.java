package com.briefready.backend.repository;

import com.briefready.backend.entity.ProjectAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectAuditEventRepository extends JpaRepository<ProjectAuditEvent, UUID> {
    List<ProjectAuditEvent> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    void deleteByProjectId(UUID projectId);
}
