package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ProjectTeamService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int INVITATION_DAYS = 7;

    private final ProjectRepository projects;
    private final UserAccountRepository users;
    private final ProjectMembershipRepository memberships;
    private final ProjectInvitationRepository invitations;
    private final OwnershipTransferRepository transfers;
    private final ProjectAuditEventRepository audit;
    private final ProjectAuthorizationService authorization;
    private final String frontendOrigin;

    public ProjectTeamService(ProjectRepository projects, UserAccountRepository users,
            ProjectMembershipRepository memberships, ProjectInvitationRepository invitations,
            OwnershipTransferRepository transfers, ProjectAuditEventRepository audit,
            ProjectAuthorizationService authorization,
            @Value("${frontend.origin:http://localhost:5173}") String frontendOrigin) {
        this.projects = projects;
        this.users = users;
        this.memberships = memberships;
        this.invitations = invitations;
        this.transfers = transfers;
        this.audit = audit;
        this.authorization = authorization;
        this.frontendOrigin = frontendOrigin.replaceAll("/+$", "");
    }

    @Transactional(readOnly = true)
    public List<MemberView> members(UUID projectId, AuthenticatedUser actor) {
        authorization.requireMember(actor, projectId);
        return memberships.findByProjectIdAndActiveTrueOrderByJoinedAtAsc(projectId).stream()
                .map(m -> new MemberView(m.getUser().getId(), m.getUser().getEmail(),
                        m.getUser().getDisplayName(), m.getRole(), m.getJoinedAt()))
                .toList();
    }

    @Transactional
    public InvitationCreated invite(UUID projectId, AuthenticatedUser actor, String email, ProjectRole role) {
        Project p = lockProject(projectId);
        ProjectMembership actorMembership = activeMembership(projectId, actor.id());
        checkCanInvite(actorMembership.getRole(), role);
        String normalizedEmail = normalizeEmail(email);
        if (invitations.existsByProjectIdAndEmailAndStatus(projectId, normalizedEmail, InvitationStatus.PENDING))
            throw new ResourceConflictException("A pending invitation already exists for this email.");
        users.findByEmail(normalizedEmail).ifPresent(existingUser -> {
            if (memberships.findByProjectIdAndUserIdAndActiveTrue(projectId, existingUser.getId()).isPresent())
                throw new ResourceConflictException("This account is already a project member.");
        });
        String token = token();
        UserAccount inviter = user(actor.id());
        ProjectInvitation invitation = ProjectInvitation.builder().project(p).email(normalizedEmail)
                .role(role).tokenHash(hash(token)).status(InvitationStatus.PENDING).invitedBy(inviter)
                .expiresAt(UtcDateTime.now().plusDays(INVITATION_DAYS)).build();
        invitations.save(invitation);
        event(p, inviter, null, "INVITATION_CREATED", null, role, normalizedEmail);
        return new InvitationCreated(invitation.getId(), normalizedEmail, role, invitation.getStatus(),
                invitation.getExpiresAt(), frontendOrigin + "/invite?token=" + token);
    }

    @Transactional
    public List<InvitationView> invitations(UUID projectId, AuthenticatedUser actor) {
        authorization.requireManager(actor, projectId);
        LocalDateTime now = UtcDateTime.now();
        List<ProjectInvitation> rows = invitations.findByProjectIdOrderByCreatedAtDesc(projectId);
        rows.stream().filter(i -> i.getStatus() == InvitationStatus.PENDING && !i.getExpiresAt().isAfter(now))
                .forEach(i -> i.setStatus(InvitationStatus.EXPIRED));
        return rows.stream().map(i -> new InvitationView(i.getId(), i.getEmail(), i.getRole(), i.getStatus(),
                i.getExpiresAt(), i.getCreatedAt(), i.getInvitedBy().getDisplayName())).toList();
    }

    @Transactional
    public AcceptResult acceptInvitation(String rawToken, AuthenticatedUser actor) {
        ProjectInvitation invitation = invitations.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found."));
        Project p = lockProject(invitation.getProject().getId());
        invitation = invitations.findById(invitation.getId()).orElseThrow();
        if (invitation.getStatus() != InvitationStatus.PENDING)
            throw new ResourceConflictException("Invitation is no longer pending.");
        if (!invitation.getExpiresAt().isAfter(UtcDateTime.now())) {
            invitation.setStatus(InvitationStatus.EXPIRED);
            return new AcceptResult(false, "Invitation expired.", p.getId());
        }
        if (!normalizeEmail(actor.email()).equals(invitation.getEmail()))
            throw new AccessDeniedException("Sign in with the email address that was invited.");
        UserAccount accepting = user(actor.id());
        ProjectMembership existing = memberships.findByProjectIdAndUserId(p.getId(), actor.id()).orElse(null);
        if (existing != null && existing.isActive())
            throw new ResourceConflictException("This account is already a project member.");
        if (existing == null) existing = ProjectMembership.builder().project(p).user(accepting).build();
        existing.setRole(invitation.getRole());
        existing.setActive(true);
        existing.setJoinedAt(UtcDateTime.now());
        existing.setRemovedAt(null);
        memberships.save(existing);
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedBy(accepting);
        invitation.setAcceptedAt(UtcDateTime.now());
        event(p, accepting, accepting, "INVITATION_ACCEPTED", null, invitation.getRole(), invitation.getEmail());
        return new AcceptResult(true, "Invitation accepted.", p.getId());
    }

    @Transactional
    public void revokeInvitation(UUID projectId, UUID invitationId, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        checkManager(projectId, actor);
        ProjectInvitation i = invitations.findById(invitationId).filter(x -> x.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found."));
        if (i.getStatus() != InvitationStatus.PENDING) throw new ResourceConflictException("Invitation is no longer pending.");
        checkCanInvite(activeMembership(projectId, actor.id()).getRole(), i.getRole());
        i.setStatus(InvitationStatus.REVOKED); i.setRevokedAt(UtcDateTime.now());
        event(p, user(actor.id()), null, "INVITATION_REVOKED", i.getRole(), null, i.getEmail());
    }

    @Transactional
    public MemberView changeRole(UUID projectId, UUID memberId, ProjectRole role, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        ProjectMembership acting = activeMembership(projectId, actor.id());
        ProjectMembership target = activeMembership(projectId, memberId);
        if (role == ProjectRole.OWNER || target.getRole() == ProjectRole.OWNER)
            throw new AccessDeniedException("Ownership can only be changed through an ownership transfer.");
        if (acting.getRole() == ProjectRole.PROJECT_MANAGER &&
                (target.getRole() == ProjectRole.PROJECT_MANAGER || role == ProjectRole.PROJECT_MANAGER))
            throw new AccessDeniedException("Project Managers can manage Developers and Viewers only.");
        if (acting.getRole() != ProjectRole.OWNER && acting.getRole() != ProjectRole.PROJECT_MANAGER)
            throw new AccessDeniedException("This project role is not permitted.");
        ProjectRole previous = target.getRole();
        target.setRole(role);
        event(p, user(actor.id()), target.getUser(), "MEMBER_ROLE_CHANGED", previous, role, null);
        return memberView(target);
    }

    @Transactional
    public void removeMember(UUID projectId, UUID memberId, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        ProjectMembership acting = activeMembership(projectId, actor.id());
        ProjectMembership target = activeMembership(projectId, memberId);
        if (target.getRole() == ProjectRole.OWNER || memberId.equals(actor.id()))
            throw new AccessDeniedException("The Owner cannot be removed; use the leave endpoint for yourself.");
        if (acting.getRole() != ProjectRole.OWNER && acting.getRole() != ProjectRole.PROJECT_MANAGER)
            throw new AccessDeniedException("This project role is not permitted.");
        if (acting.getRole() == ProjectRole.PROJECT_MANAGER && target.getRole() == ProjectRole.PROJECT_MANAGER)
            throw new AccessDeniedException("Project Managers cannot remove other Project Managers.");
        target.setActive(false); target.setRemovedAt(UtcDateTime.now());
        event(p, user(actor.id()), target.getUser(), "MEMBER_REMOVED", target.getRole(), null, null);
    }

    @Transactional
    public void leave(UUID projectId, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        ProjectMembership membership = activeMembership(projectId, actor.id());
        if (membership.getRole() == ProjectRole.OWNER)
            throw new ResourceConflictException("Transfer ownership before leaving the project.");
        if (!memberships.existsByProjectIdAndRoleAndActiveTrue(projectId, ProjectRole.OWNER))
            throw new ResourceConflictException("An Owner must remain in the project.");
        membership.setActive(false); membership.setRemovedAt(UtcDateTime.now());
        event(p, user(actor.id()), user(actor.id()), "MEMBER_LEFT", membership.getRole(), null, null);
    }

    @Transactional
    public TransferCreated createTransfer(UUID projectId, UUID targetId, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        authorization.requireOwner(actor, projectId);
        if (targetId.equals(actor.id())) throw new ResourceConflictException("Choose another project member.");
        ProjectMembership target = activeMembership(projectId, targetId);
        UserAccount owner = user(actor.id());
        transfers.findByProjectIdAndStatus(projectId, OwnershipTransferStatus.PENDING).forEach(t -> {
            t.setStatus(OwnershipTransferStatus.REVOKED); t.setRevokedAt(UtcDateTime.now());
        });
        String raw = token();
        OwnershipTransfer transfer = OwnershipTransfer.builder().project(p).fromUser(owner).toUser(target.getUser())
                .tokenHash(hash(raw)).status(OwnershipTransferStatus.PENDING)
                .expiresAt(UtcDateTime.now().plusDays(INVITATION_DAYS)).build();
        transfers.save(transfer);
        event(p, owner, target.getUser(), "OWNERSHIP_TRANSFER_PROPOSED", ProjectRole.OWNER,
                target.getRole(), null);
        return new TransferCreated(transfer.getId(), target.getUser().getId(), transfer.getExpiresAt(),
                frontendOrigin + "/ownership?token=" + raw);
    }

    @Transactional
    public AcceptResult acceptTransfer(String rawToken, AuthenticatedUser actor) {
        OwnershipTransfer transfer = transfers.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new ResourceNotFoundException("Ownership transfer not found."));
        Project p = lockProject(transfer.getProject().getId());
        transfer = transfers.findById(transfer.getId()).orElseThrow();
        if (transfer.getStatus() != OwnershipTransferStatus.PENDING)
            throw new ResourceConflictException("Ownership transfer is no longer pending.");
        if (!transfer.getToUser().getId().equals(actor.id()))
            throw new AccessDeniedException("Only the proposed recipient can accept this transfer.");
        if (!transfer.getExpiresAt().isAfter(UtcDateTime.now())) {
            transfer.setStatus(OwnershipTransferStatus.EXPIRED);
            return new AcceptResult(false, "Ownership transfer expired.", p.getId());
        }
        ProjectMembership previous = activeMembership(p.getId(), transfer.getFromUser().getId());
        ProjectMembership next = activeMembership(p.getId(), actor.id());
        if (previous.getRole() != ProjectRole.OWNER)
            throw new ResourceConflictException("The initiating user is no longer the project Owner.");
        if (next.getRole() == ProjectRole.OWNER)
            throw new ResourceConflictException("The recipient is already the project Owner.");
        previous.setRole(ProjectRole.PROJECT_MANAGER);
        memberships.flush();
        next.setRole(ProjectRole.OWNER);
        memberships.flush();
        transfer.setStatus(OwnershipTransferStatus.ACCEPTED);
        transfer.setAcceptedAt(UtcDateTime.now());
        event(p, user(actor.id()), previous.getUser(), "OWNERSHIP_TRANSFER_ACCEPTED", ProjectRole.OWNER,
                ProjectRole.PROJECT_MANAGER, null);
        return new AcceptResult(true, "Ownership transferred.", p.getId());
    }

    @Transactional
    public void revokeTransfer(UUID projectId, UUID transferId, AuthenticatedUser actor) {
        Project p = lockProject(projectId);
        authorization.requireOwner(actor, projectId);
        OwnershipTransfer t = transfers.findById(transferId).filter(x -> x.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Ownership transfer not found."));
        if (t.getStatus() != OwnershipTransferStatus.PENDING) throw new ResourceConflictException("Transfer is no longer pending.");
        t.setStatus(OwnershipTransferStatus.REVOKED); t.setRevokedAt(UtcDateTime.now());
        event(p, user(actor.id()), t.getToUser(), "OWNERSHIP_TRANSFER_REVOKED", null, null, null);
    }

    @Transactional(readOnly = true)
    public List<AuditView> history(UUID projectId, AuthenticatedUser actor) {
        authorization.requireManager(actor, projectId);
        return audit.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(e ->
                new AuditView(e.getId(), e.getEventType(), e.getActor() == null ? null : e.getActor().getDisplayName(),
                        e.getSubject() == null ? null : e.getSubject().getDisplayName(), e.getPreviousRole(),
                        e.getNextRole(), e.getDetails(), e.getCreatedAt())).toList();
    }

    private void checkManager(UUID projectId, AuthenticatedUser actor) {
        authorization.requireManager(actor, projectId);
    }
    private void checkCanInvite(ProjectRole actor, ProjectRole requested) {
        if (requested == null || requested == ProjectRole.OWNER) throw new AccessDeniedException("Owner cannot be assigned through invitation.");
        if (actor == ProjectRole.OWNER) return;
        if (actor != ProjectRole.PROJECT_MANAGER || (requested != ProjectRole.DEVELOPER && requested != ProjectRole.VIEWER))
            throw new AccessDeniedException("Project Managers can invite Developers and Viewers only.");
    }
    private Project lockProject(UUID id) { return projects.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Project " + id + " was not found")); }
    private ProjectMembership activeMembership(UUID projectId, UUID userId) { return memberships.findByProjectIdAndUserIdAndActiveTrue(projectId, userId).orElseThrow(() -> new ResourceNotFoundException("Active project member not found.")); }
    private UserAccount user(UUID id) { return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found.")); }
    private MemberView memberView(ProjectMembership m) { return new MemberView(m.getUser().getId(), m.getUser().getEmail(), m.getUser().getDisplayName(), m.getRole(), m.getJoinedAt()); }
    private void event(Project project, UserAccount actor, UserAccount subject, String type, ProjectRole before, ProjectRole after, String details) {
        audit.save(ProjectAuditEvent.builder().project(project).actor(actor).subject(subject).eventType(type).previousRole(before).nextRole(after).details(details).createdAt(UtcDateTime.now()).build());
    }
    private String normalizeEmail(String email) { return email == null ? "" : email.trim().toLowerCase(Locale.ROOT); }
    private String token() { byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }

    public record MemberView(UUID userId, String email, String displayName, ProjectRole role, LocalDateTime joinedAt) {}
    public record InvitationCreated(UUID id, String email, ProjectRole role, InvitationStatus status, LocalDateTime expiresAt, String acceptanceUrl) {}
    public record InvitationView(UUID id, String email, ProjectRole role, InvitationStatus status, LocalDateTime expiresAt, LocalDateTime createdAt, String invitedBy) {}
    public record TransferCreated(UUID id, UUID recipientUserId, LocalDateTime expiresAt, String acceptanceUrl) {}
    public record AcceptResult(boolean accepted, String message, UUID projectId) {}
    public record AuditView(UUID id, String eventType, String actor, String subject, ProjectRole previousRole, ProjectRole nextRole, String details, LocalDateTime createdAt) {}
}
