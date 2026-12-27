package com.briefready.backend.controller;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.service.ProjectDashboardService;
import com.briefready.backend.service.ProjectDeletionService;
import com.briefready.backend.service.ProjectReadService;
import com.briefready.backend.service.ProjectAuthorizationService;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectReadService projectReadService;
    private final ProjectDashboardService projectDashboardService;
    private final ProjectDeletionService projectDeletionService;
    private final ProjectAuthorizationService authorizationService;

    public ProjectController(
            ProjectReadService projectReadService,
            ProjectDashboardService projectDashboardService,
            ProjectDeletionService projectDeletionService,
            ProjectAuthorizationService authorizationService) {
        this.projectReadService = projectReadService;
        this.projectDashboardService = projectDashboardService;
        this.projectDeletionService = projectDeletionService;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<List<ProjectDashboardItemDTO>> getDashboard(
            @AuthenticationPrincipal AuthenticatedUser user) {
        var projectIds = authorizationService.accessibleProjectIds(user.id());
        return ResponseEntity.ok(projectDashboardService.getDashboard().stream()
                .filter(item -> projectIds.contains(item.getId()))
                .toList());
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponseDTO>> getProjects(
            @AuthenticationPrincipal AuthenticatedUser user) {
        var projectIds = authorizationService.accessibleProjectIds(user.id());
        return ResponseEntity.ok(projectReadService.getProjects().stream()
                .filter(item -> projectIds.contains(item.getId()))
                .toList());
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponseDTO> getProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getProject(projectId));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> deleteProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireOwner(user, projectId);
        projectDeletionService.deleteProject(projectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{projectId}/requirements")
    public ResponseEntity<List<RequirementResponseDTO>> getRequirements(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getRequirements(projectId));
    }

    @GetMapping("/{projectId}/evidence")
    public ResponseEntity<List<EvidenceResponseDTO>> getEvidence(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getEvidence(projectId));
    }

    @GetMapping("/{projectId}/clarifications")
    public ResponseEntity<List<ClarificationResponseDTO>> getClarifications(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getClarifications(projectId));
    }

    @GetMapping("/{projectId}/graph")
    public ResponseEntity<ProjectGraphResponseDTO> getGraph(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getGraph(projectId));
    }

    @GetMapping("/{projectId}/versions")
    public ResponseEntity<List<BriefVersionSummaryDTO>> getVersions(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(projectReadService.getBriefVersions(projectId));
    }

    @GetMapping("/{projectId}/versions/{versionNumber}")
    public ResponseEntity<BriefVersionResponseDTO> getVersion(
            @PathVariable UUID projectId,
            @PathVariable Integer versionNumber,
            @AuthenticationPrincipal AuthenticatedUser user) {
        authorizationService.requireMember(user, projectId);
        return ResponseEntity.ok(
                projectReadService.getBriefVersion(projectId, versionNumber));
    }
}
