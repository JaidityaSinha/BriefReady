package com.briefready.backend.controller;

import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.security.AuthenticatedUser;
import com.briefready.backend.service.ProjectTeamService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/team")
public class ProjectTeamController {
    private final ProjectTeamService team;
    public ProjectTeamController(ProjectTeamService team) { this.team = team; }

    @GetMapping("/members")
    public List<ProjectTeamService.MemberView> members(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) { return team.members(projectId, user); }

    @PutMapping("/members/{userId}/role")
    public ProjectTeamService.MemberView role(@PathVariable UUID projectId, @PathVariable UUID userId,
            @Valid @RequestBody RoleRequest request, @AuthenticationPrincipal AuthenticatedUser user) {
        return team.changeRole(projectId, userId, request.role(), user);
    }

    @DeleteMapping("/members/{userId}")
    public ResponseEntity<Void> remove(@PathVariable UUID projectId, @PathVariable UUID userId,
            @AuthenticationPrincipal AuthenticatedUser user) { team.removeMember(projectId, userId, user); return ResponseEntity.noContent().build(); }

    @PostMapping("/leave")
    public ResponseEntity<Void> leave(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) { team.leave(projectId, user); return ResponseEntity.noContent().build(); }

    @PostMapping("/invitations")
    public ResponseEntity<ProjectTeamService.InvitationCreated> invite(@PathVariable UUID projectId,
            @Valid @RequestBody InviteRequest request, @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(team.invite(projectId, user, request.email(), request.role()));
    }

    @GetMapping("/invitations")
    public List<ProjectTeamService.InvitationView> invitations(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) { return team.invitations(projectId, user); }

    @PostMapping("/invitations/{invitationId}/revoke")
    public ResponseEntity<Void> revokeInvitation(@PathVariable UUID projectId, @PathVariable UUID invitationId,
            @AuthenticationPrincipal AuthenticatedUser user) { team.revokeInvitation(projectId, invitationId, user); return ResponseEntity.noContent().build(); }

    @PostMapping("/invitations/{invitationId}/resend")
    public ProjectTeamService.InvitationCreated resendInvitation(@PathVariable UUID projectId,
            @PathVariable UUID invitationId, @AuthenticationPrincipal AuthenticatedUser user) {
        return team.resendInvitation(projectId, invitationId, user);
    }

    @PostMapping("/ownership-transfers")
    public ResponseEntity<ProjectTeamService.TransferCreated> transfer(@PathVariable UUID projectId,
            @Valid @RequestBody TransferRequest request, @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(team.createTransfer(projectId, request.userId(), user));
    }

    @PostMapping("/ownership-transfers/{transferId}/revoke")
    public ResponseEntity<Void> revokeTransfer(@PathVariable UUID projectId, @PathVariable UUID transferId,
            @AuthenticationPrincipal AuthenticatedUser user) { team.revokeTransfer(projectId, transferId, user); return ResponseEntity.noContent().build(); }

    @GetMapping("/audit")
    public List<ProjectTeamService.AuditView> audit(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) { return team.history(projectId, user); }

    public record RoleRequest(@NotNull ProjectRole role) {}
    public record InviteRequest(@NotBlank @Email String email, @NotNull ProjectRole role) {}
    public record TransferRequest(@NotNull UUID userId) {}
}
