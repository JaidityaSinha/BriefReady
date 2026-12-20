package com.briefready.backend.controller;

import com.briefready.backend.dto.response.*;
import com.briefready.backend.service.ProjectDashboardService;
import com.briefready.backend.service.ProjectDeletionService;
import com.briefready.backend.service.ProjectReadService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectReadService projectReadService;
    private final ProjectDashboardService projectDashboardService;
    private final ProjectDeletionService projectDeletionService;

    public ProjectController(
            ProjectReadService projectReadService,
            ProjectDashboardService projectDashboardService,
            ProjectDeletionService projectDeletionService) {
        this.projectReadService = projectReadService;
        this.projectDashboardService = projectDashboardService;
        this.projectDeletionService = projectDeletionService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<List<ProjectDashboardItemDTO>> getDashboard() {
        return ResponseEntity.ok(projectDashboardService.getDashboard());
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponseDTO>> getProjects() {
        return ResponseEntity.ok(projectReadService.getProjects());
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponseDTO> getProject(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getProject(projectId));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> deleteProject(
            @PathVariable UUID projectId) {
        projectDeletionService.deleteProject(projectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{projectId}/requirements")
    public ResponseEntity<List<RequirementResponseDTO>> getRequirements(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getRequirements(projectId));
    }

    @GetMapping("/{projectId}/evidence")
    public ResponseEntity<List<EvidenceResponseDTO>> getEvidence(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getEvidence(projectId));
    }

    @GetMapping("/{projectId}/clarifications")
    public ResponseEntity<List<ClarificationResponseDTO>> getClarifications(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getClarifications(projectId));
    }

    @GetMapping("/{projectId}/graph")
    public ResponseEntity<ProjectGraphResponseDTO> getGraph(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getGraph(projectId));
    }

    @GetMapping("/{projectId}/versions")
    public ResponseEntity<List<BriefVersionSummaryDTO>> getVersions(
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(projectReadService.getBriefVersions(projectId));
    }

    @GetMapping("/{projectId}/versions/{versionNumber}")
    public ResponseEntity<BriefVersionResponseDTO> getVersion(
            @PathVariable UUID projectId,
            @PathVariable Integer versionNumber) {
        return ResponseEntity.ok(
                projectReadService.getBriefVersion(projectId, versionNumber));
    }
}
