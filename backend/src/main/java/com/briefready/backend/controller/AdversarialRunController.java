package com.briefready.backend.controller;

import com.briefready.backend.dto.response.AdversarialRunResponseDTO;
import com.briefready.backend.security.AuthenticatedUser;
import com.briefready.backend.service.AdversarialRunService;
import com.briefready.backend.service.ProjectAuthorizationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/adversarial/runs")
public class AdversarialRunController {
    private final AdversarialRunService runs;
    private final ProjectAuthorizationService authorization;

    public AdversarialRunController(AdversarialRunService runs,
            ProjectAuthorizationService authorization) {
        this.runs = runs;
        this.authorization = authorization;
    }

    @PostMapping
    public ResponseEntity<AdversarialRunResponseDTO> start(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorization.requireParticipant(user, projectId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(runs.start(projectId, user));
    }

    @GetMapping
    public List<AdversarialRunResponseDTO> list(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorization.requireMember(user, projectId);
        return runs.list(projectId);
    }

    @GetMapping("/{runId}")
    public AdversarialRunResponseDTO get(@PathVariable UUID projectId,
            @PathVariable UUID runId, @AuthenticationPrincipal AuthenticatedUser user) {
        authorization.requireMember(user, projectId);
        return runs.get(projectId, runId);
    }
}
