package com.briefready.backend.controller;

import com.briefready.backend.dto.request.ScopeDriftAnalysisRequest;
import com.briefready.backend.dto.response.ScopeChangeResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftAnalysisResponseDTO;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.service.ScopeChangePersistenceService;
import com.briefready.backend.service.ScopeDriftService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/scope-drift")
public class ScopeDriftController {

    private final ScopeDriftService scopeDriftService;
    private final ScopeChangePersistenceService persistenceService;

    public ScopeDriftController(
            ScopeDriftService scopeDriftService,
            ScopeChangePersistenceService persistenceService) {
        this.scopeDriftService = scopeDriftService;
        this.persistenceService = persistenceService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<ScopeDriftAnalysisResponseDTO> analyze(
            @PathVariable UUID projectId,
            @Valid @RequestBody ScopeDriftAnalysisRequest request) {
        return ResponseEntity.ok(scopeDriftService.analyze(
                projectId, request.getNewClientRequest().trim()));
    }

    @GetMapping("/changes")
    public ResponseEntity<List<ScopeChangeResponseDTO>> getChanges(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(
                persistenceService.getProjectChanges(projectId));
    }

    @PostMapping("/changes/{changeId}/accept")
    public ResponseEntity<ScopeChangeResponseDTO> accept(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId) {
        return ResponseEntity.ok(persistenceService.reviewChange(
                projectId, changeId, ScopeChangeReviewStatus.ACCEPTED));
    }

    @PostMapping("/changes/{changeId}/reject")
    public ResponseEntity<ScopeChangeResponseDTO> reject(
            @PathVariable UUID projectId,
            @PathVariable UUID changeId) {
        return ResponseEntity.ok(persistenceService.reviewChange(
                projectId, changeId, ScopeChangeReviewStatus.REJECTED));
    }
}
