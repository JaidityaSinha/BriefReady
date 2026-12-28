package com.briefready.backend.repository;

import com.briefready.backend.entity.ProjectInvitation;
import com.briefready.backend.enums.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectInvitationRepository extends JpaRepository<ProjectInvitation, UUID> {
    Optional<ProjectInvitation> findByTokenHash(String tokenHash);
    Optional<ProjectInvitation> findFirstByProjectIdAndEmailAndStatusOrderByCreatedAtDesc(
            @Param("projectId") UUID projectId, @Param("email") String email,
            @Param("status") InvitationStatus status);
    @Query("select invitation from ProjectInvitation invitation join fetch invitation.invitedBy "
            + "where invitation.project.id = :projectId order by invitation.createdAt desc")
    List<ProjectInvitation> findByProjectIdOrderByCreatedAtDesc(@Param("projectId") UUID projectId);
    @Query("select invitation from ProjectInvitation invitation join fetch invitation.project "
            + "join fetch invitation.invitedBy where invitation.email = :email "
            + "order by invitation.createdAt desc")
    List<ProjectInvitation> findByEmailOrderByCreatedAtDesc(@Param("email") String email);
    boolean existsByProjectIdAndEmailAndStatus(UUID projectId, String email, InvitationStatus status);
    List<ProjectInvitation> findByProjectIdAndStatus(UUID projectId, InvitationStatus status);
    void deleteByProjectId(UUID projectId);
}
