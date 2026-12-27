package com.briefready.backend.repository;

import com.briefready.backend.entity.ProjectInvitation;
import com.briefready.backend.enums.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectInvitationRepository extends JpaRepository<ProjectInvitation, UUID> {
    Optional<ProjectInvitation> findByTokenHash(String tokenHash);
    List<ProjectInvitation> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    boolean existsByProjectIdAndEmailAndStatus(UUID projectId, String email, InvitationStatus status);
    List<ProjectInvitation> findByProjectIdAndStatus(UUID projectId, InvitationStatus status);
    void deleteByProjectId(UUID projectId);
}
