package com.briefready.backend.controller;

import com.briefready.backend.dto.response.AdversarialRunResponseDTO;
import com.briefready.backend.dto.request.AdversarialFindingReviewRequest;
import com.briefready.backend.dto.request.AdversarialResolutionBatchRequest;
import com.briefready.backend.dto.response.AdversarialFindingResponseDTO;
import com.briefready.backend.dto.response.AdversarialFindingReviewEventDTO;
import com.briefready.backend.dto.response.AdversarialGraphResponseDTO;
import com.briefready.backend.service.AdversarialGraphService;
import com.briefready.backend.service.AdversarialFindingReviewService;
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
    private final AdversarialFindingReviewService review;
    private final AdversarialGraphService graph;

    public AdversarialRunController(AdversarialRunService runs,
            ProjectAuthorizationService authorization, AdversarialFindingReviewService review,
            AdversarialGraphService graph) {
        this.runs = runs;
        this.authorization = authorization;
        this.review = review;
        this.graph = graph;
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

    @PostMapping("/{runId}/analysts/{analyst}/retry")
    public ResponseEntity<Void> retry(@PathVariable UUID projectId, @PathVariable UUID runId,
            @PathVariable String analyst, @AuthenticationPrincipal AuthenticatedUser user) {
        authorization.requireParticipant(user, projectId);
        runs.retry(projectId, runId, analyst.toUpperCase(java.util.Locale.ROOT));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{runId}/findings/{findingId}/review")
    public AdversarialFindingResponseDTO review(@PathVariable UUID projectId, @PathVariable UUID runId,
            @PathVariable UUID findingId, @RequestBody @jakarta.validation.Valid AdversarialFindingReviewRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        if(request.status()==com.briefready.backend.enums.AdversarialReviewStatus.ADDRESSED && !request.responseOnly())
            authorization.requireManager(user,projectId);
        else authorization.requireParticipant(user, projectId);
        return review.review(projectId,runId,findingId,request,user);
    }

    @PostMapping("/{runId}/resolutions")
    public List<AdversarialFindingResponseDTO> resolveBatch(@PathVariable UUID projectId,@PathVariable UUID runId,
            @RequestBody @jakarta.validation.Valid AdversarialResolutionBatchRequest request,
            @AuthenticationPrincipal AuthenticatedUser user){
        authorization.requireManager(user,projectId);
        return review.resolveBatch(projectId,runId,request.resolutions(),user);
    }

    @GetMapping("/{runId}/findings/{findingId}/review-history")
    public List<AdversarialFindingReviewEventDTO> reviewHistory(@PathVariable UUID projectId,@PathVariable UUID runId,
            @PathVariable UUID findingId,@AuthenticationPrincipal AuthenticatedUser user){
        authorization.requireMember(user,projectId); return review.history(projectId,runId,findingId);
    }

    @GetMapping("/{runId}/graph")
    public AdversarialGraphResponseDTO graph(@PathVariable UUID projectId,@PathVariable UUID runId,
            @AuthenticationPrincipal AuthenticatedUser user){
        authorization.requireMember(user,projectId); return graph.get(projectId,runId);
    }
}
