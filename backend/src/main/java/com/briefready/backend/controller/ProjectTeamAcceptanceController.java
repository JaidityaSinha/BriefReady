package com.briefready.backend.controller;

import com.briefready.backend.security.AuthenticatedUser;
import com.briefready.backend.service.ProjectTeamService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/team")
public class ProjectTeamAcceptanceController {
    private final ProjectTeamService team;
    public ProjectTeamAcceptanceController(ProjectTeamService team) { this.team = team; }

    @PostMapping("/invitations/accept")
    public ResponseEntity<ProjectTeamService.AcceptResult> acceptInvitation(@Valid @RequestBody TokenRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectTeamService.AcceptResult result = team.acceptInvitation(request.token(), user);
        return ResponseEntity.status(result.accepted() ? HttpStatus.OK : HttpStatus.GONE).body(result);
    }

    @GetMapping("/invitations/received")
    public List<ProjectTeamService.ReceivedInvitationView> receivedInvitations(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return team.receivedInvitations(user);
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ResponseEntity<ProjectTeamService.InvitationActionResult> acceptReceivedInvitation(
            @PathVariable UUID invitationId, @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectTeamService.InvitationActionResult result = team.acceptInvitationForRecipient(invitationId, user);
        return ResponseEntity.status(result.successful() ? HttpStatus.OK : HttpStatus.GONE).body(result);
    }

    @PostMapping("/invitations/{invitationId}/reject")
    public ResponseEntity<ProjectTeamService.InvitationActionResult> rejectInvitation(
            @PathVariable UUID invitationId, @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectTeamService.InvitationActionResult result = team.rejectInvitation(invitationId, user);
        return ResponseEntity.status(result.successful() ? HttpStatus.OK : HttpStatus.GONE).body(result);
    }

    @PostMapping("/ownership-transfers/accept")
    public ResponseEntity<ProjectTeamService.AcceptResult> acceptTransfer(@Valid @RequestBody TokenRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectTeamService.AcceptResult result = team.acceptTransfer(request.token(), user);
        return ResponseEntity.status(result.accepted() ? HttpStatus.OK : HttpStatus.GONE).body(result);
    }

    public record TokenRequest(@NotBlank String token) {}
}
