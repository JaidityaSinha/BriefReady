package com.briefready.backend.controller;

import com.briefready.backend.dto.request.*;
import com.briefready.backend.dto.response.*;
import com.briefready.backend.service.ProjectMutationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class ProjectMutationController {

    private final ProjectMutationService projectMutationService;

    public ProjectMutationController(ProjectMutationService projectMutationService) {
        this.projectMutationService = projectMutationService;
    }

    @PostMapping("/requirements")
    public ResponseEntity<RequirementResponseDTO> createRequirement(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateRequirementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectMutationService.createRequirement(projectId, request));
    }

    @PutMapping("/requirements/{requirementId}")
    public ResponseEntity<RequirementResponseDTO> updateRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId,
            @Valid @RequestBody UpdateRequirementRequest request) {
        return ResponseEntity.ok(projectMutationService.updateRequirement(
                projectId, requirementId, request));
    }

    @PostMapping("/requirements/{requirementId}/approve")
    public ResponseEntity<RequirementResponseDTO> approveRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId) {
        return ResponseEntity.ok(projectMutationService.approveRequirement(
                projectId, requirementId));
    }

    @PostMapping("/requirements/{requirementId}/reject")
    public ResponseEntity<RequirementResponseDTO> rejectRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId) {
        return ResponseEntity.ok(projectMutationService.rejectRequirement(
                projectId, requirementId));
    }

    @DeleteMapping("/requirements/{requirementId}")
    public ResponseEntity<Void> deleteRequirement(
            @PathVariable UUID projectId,
            @PathVariable UUID requirementId) {
        projectMutationService.deleteRequirement(projectId, requirementId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/clarifications/{clarificationId}/answer")
    public ResponseEntity<ClarificationResponseDTO> answerClarification(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId,
            @Valid @RequestBody ClarificationAnswerRequest request) {
        return ResponseEntity.ok(projectMutationService.answerClarification(
                projectId, clarificationId, request));
    }

    @PostMapping("/clarifications/{clarificationId}/resolve")
    public ResponseEntity<ClarificationResponseDTO> resolveClarification(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId) {
        return ResponseEntity.ok(projectMutationService.resolveClarification(
                projectId, clarificationId));
    }

    @PostMapping("/clarifications/{clarificationId}/decisions")
    public ResponseEntity<DecisionResponseDTO> createDecision(
            @PathVariable UUID projectId,
            @PathVariable UUID clarificationId,
            @Valid @RequestBody CreateDecisionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectMutationService.createDecision(
                        projectId, clarificationId, request));
    }
}
