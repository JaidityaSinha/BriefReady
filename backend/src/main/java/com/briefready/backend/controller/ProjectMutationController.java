package com.briefready.backend.controller;

import com.briefready.backend.dto.request.*;
import com.briefready.backend.dto.response.*;
import com.briefready.backend.service.ProjectMutationService;
import com.briefready.backend.service.ProjectAuthorizationService;
import com.briefready.backend.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class ProjectMutationController {

    private final ProjectMutationService projectMutationService;
    private final ProjectAuthorizationService authorizationService;

    public ProjectMutationController(
            ProjectMutationService projectMutationService,
            ProjectAuthorizationService authorizationService) {
        this.projectMutationService = projectMutationService;
        this.authorizationService = authorizationService;
    }

    @PostMapping("/requirements")
    public ResponseEntity<RequirementResponseDTO> createRequirement(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateRequirementRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireParticipant(user, projectId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectMutationService.createRequirement(projectId, request));
    }

    @PutMapping("/requirements/{requirementId}")
    public ResponseEntity<RequirementResponseDTO> updateRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId,
            @Valid @RequestBody UpdateRequirementRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireRequirementEditor(
                user, projectId, requirementId);
        return ResponseEntity.ok(projectMutationService.updateRequirement(
                projectId, requirementId, request));
    }

    @PostMapping("/requirements/{requirementId}/approve")
    public ResponseEntity<RequirementResponseDTO> approveRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(projectMutationService.approveRequirement(
                projectId, requirementId));
    }

    @PostMapping("/requirements/{requirementId}/reject")
    public ResponseEntity<RequirementResponseDTO> rejectRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(projectMutationService.rejectRequirement(
                projectId, requirementId));
    }

    @DeleteMapping("/requirements/{requirementId}")
    public ResponseEntity<Void> deleteRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        projectMutationService.deleteRequirement(projectId, requirementId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/clarifications/{clarificationId}/answer")
    public ResponseEntity<ClarificationResponseDTO> answerClarification(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId,
            @Valid @RequestBody ClarificationAnswerRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireParticipant(user, projectId);
        return ResponseEntity.ok(projectMutationService.answerClarification(
                projectId, clarificationId, request));
    }

    @PostMapping("/clarifications/{clarificationId}/resolve")
    public ResponseEntity<ClarificationResponseDTO> resolveClarification(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireManager(user, projectId);
        return ResponseEntity.ok(projectMutationService.resolveClarification(
                projectId, clarificationId));
    }

    @PostMapping("/clarifications/{clarificationId}/decisions")
    public ResponseEntity<DecisionResponseDTO> createDecision(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId,
            @Valid @RequestBody CreateDecisionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireParticipant(user, projectId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectMutationService.createDecision(
                        projectId, clarificationId, request));
    }
}
