package com.briefready.backend.controller;

import com.briefready.backend.security.AuthenticatedUser;
import com.briefready.backend.service.ProjectTeamService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping("/ownership-transfers/accept")
    public ResponseEntity<ProjectTeamService.AcceptResult> acceptTransfer(@Valid @RequestBody TokenRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectTeamService.AcceptResult result = team.acceptTransfer(request.token(), user);
        return ResponseEntity.status(result.accepted() ? HttpStatus.OK : HttpStatus.GONE).body(result);
    }

    public record TokenRequest(@NotBlank String token) {}
}
