package com.briefready.backend.controller;

import com.briefready.backend.dto.request.ScopeDriftAnalysisRequest;
import com.briefready.backend.dto.request.ScopeChangeApplicationRequest;
import com.briefready.backend.dto.request.ScopeChangeClassificationRequest;
import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftAnalysisResponseDTO;
import com.briefready.backend.enums.ScopeRemovalReviewStatus;
import com.briefready.backend.service.ScopeChangePersistenceService;
import com.briefready.backend.service.ScopeDriftService;
import com.briefready.backend.service.ProjectAuthorizationService;
import com.briefready.backend.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/scope-drift")
public class ScopeDriftController {

    private final ScopeDriftService scopeDriftService;
    private final ScopeChangePersistenceService persistenceService;
    private final ProjectAuthorizationService authorizationService;

    public ScopeDriftController(
            ScopeDriftService scopeDriftService,
            ScopeChangePersistenceService persistenceService,
            ProjectAuthorizationService authorizationService) {
        this.scopeDriftService = scopeDriftService;
        this.persistenceService = persistenceService;
        this.authorizationService = authorizationService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<ScopeDriftAnalysisResponseDTO> analyze(
            @PathVariable UUID projectId,
            @Valid @RequestBody ScopeDriftAnalysisRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(scopeDriftService.analyze(
                projectId, request.getNewClientRequest()));
    }

    @GetMapping("/changes")
    public ResponseEntity<List<ScopeChangeResponseDTO>> getChanges(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(
                persistenceService.getProjectChanges(projectId));
    }

    @PostMapping("/changes/{changeId}/accept")
    public ResponseEntity<ScopeChangeResponseDTO> accept(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId,
            @RequestBody(required = false)
            ScopeChangeApplicationRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(persistenceService.applyChange(
                projectId, changeId,
                request != null && Boolean.TRUE.equals(request.getConfirmed())));
    }

    @PostMapping("/changes/{changeId}/reject")
    public ResponseEntity<ScopeChangeResponseDTO> reject(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(
                persistenceService.rejectChange(projectId, changeId));
    }

    @PutMapping("/changes/{changeId}/classification")
    public ResponseEntity<ScopeChangeResponseDTO> resolveClassification(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId,
            @Valid @RequestBody ScopeChangeClassificationRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(persistenceService.resolveClassification(
                projectId, changeId, request.changeType(),
                request.affectedRequirementIds(), user));
    }

    @PostMapping("/changes/{changeId}/removal-approve")
    public ResponseEntity<ScopeChangeResponseDTO> approveRemoval(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(persistenceService.reviewRemovalProposal(
                projectId, changeId, ScopeRemovalReviewStatus.APPROVED));
    }

    @PostMapping("/changes/{changeId}/removal-reject")
    public ResponseEntity<ScopeChangeResponseDTO> rejectRemoval(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(persistenceService.reviewRemovalProposal(
                projectId, changeId, ScopeRemovalReviewStatus.REJECTED));
    }
}
