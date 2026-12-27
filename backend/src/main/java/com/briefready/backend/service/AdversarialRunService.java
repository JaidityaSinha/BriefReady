package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialFindingResponseDTO;
import com.briefready.backend.dto.response.AdversarialRunResponseDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.entity.Project;
import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AdversarialRunService {
    private static final Set<AdversarialRunStatus> ACTIVE =
            Set.of(AdversarialRunStatus.PENDING, AdversarialRunStatus.RUNNING);

    private final ProjectRepository projects;
    private final UserAccountRepository users;
    private final AdversarialRunRepository runs;
    private final AdversarialFindingRepository findings;
    private final AdversarialContextSnapshotService snapshots;
    private final AdversarialRunWorker worker;
    private final ObjectMapper mapper;

    public AdversarialRunService(ProjectRepository projects, UserAccountRepository users,
            AdversarialRunRepository runs, AdversarialFindingRepository findings,
            AdversarialContextSnapshotService snapshots, AdversarialRunWorker worker,
            ObjectMapper mapper) {
        this.projects = projects;
        this.users = users;
        this.runs = runs;
        this.findings = findings;
        this.snapshots = snapshots;
        this.worker = worker;
        this.mapper = mapper;
    }

    @Transactional
    public AdversarialRunResponseDTO start(UUID projectId, AuthenticatedUser actor) {
        Project project = projects.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project " + projectId + " was not found"));
        if (runs.existsByProjectIdAndStatusIn(projectId, ACTIVE)) {
            throw new ResourceConflictException("An adversarial analysis is already active for this project.");
        }
        var snapshot = snapshots.capture(projectId);
        AdversarialRun run = runs.save(AdversarialRun.builder().project(project)
                .createdBy(users.findById(actor.id()).orElseThrow(() ->
                        new ResourceNotFoundException("User was not found")))
                .briefVersion(snapshot.briefVersion()).status(AdversarialRunStatus.PENDING)
                .contextSnapshot(snapshot.content()).contentHash(snapshot.contentHash()).build());
        UUID runId = run.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    try { worker.execute(runId); }
                    catch (RuntimeException exception) {
                        // Keep the persisted run from blocking subsequent analyses if dispatch fails.
                        try {
                            runs.findById(runId).ifPresent(pending -> {
                                pending.setStatus(AdversarialRunStatus.FAILED);
                                pending.setFailureMessage("Adversarial analysis could not be scheduled.");
                                pending.setCompletedAt(java.time.LocalDateTime.now());
                                runs.save(pending);
                            });
                        } catch (RuntimeException ignored) { }
                    }
                }
            });
        } else {
            worker.execute(runId);
        }
        return toResponse(run, List.of(), false);
    }

    @Transactional(readOnly = true)
    public List<AdversarialRunResponseDTO> list(UUID projectId) {
        return runs.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(run -> toResponse(run, findings.findByRunIdOrderByCreatedAtAsc(run.getId()), false))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdversarialRunResponseDTO get(UUID projectId, UUID runId) {
        AdversarialRun run = runs.findByIdAndProjectId(runId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Adversarial run " + runId + " was not found"));
        return toResponse(run, findings.findByRunIdOrderByCreatedAtAsc(runId), true);
    }

    private AdversarialRunResponseDTO toResponse(AdversarialRun run,
            List<AdversarialFinding> savedFindings, boolean includeSnapshot) {
        return new AdversarialRunResponseDTO(run.getId(), run.getProject().getId(),
                run.getCreatedBy().getId(), run.getBriefVersion() == null ? null : run.getBriefVersion().getId(),
                run.getBriefVersion() == null ? null : run.getBriefVersion().getVersionNumber(),
                run.getStatus(), includeSnapshot ? run.getContextSnapshot() : null,
                run.getContentHash(), run.getCreatedAt(),
                run.getStartedAt(), run.getCompletedAt(), run.getFailureMessage(),
                savedFindings.stream().map(this::toFinding).toList());
    }

    private AdversarialFindingResponseDTO toFinding(AdversarialFinding finding) {
        return new AdversarialFindingResponseDTO(finding.getId(), finding.getRun().getId(),
                finding.getAnalyst(), finding.getTitle(), finding.getFailureScenario(),
                readUuidList(finding.getAffectedRequirementIds()), readStringList(finding.getEvidence()),
                finding.getSeverity(), finding.getLikelihood(), finding.getConfidence(), finding.getPriority(),
                finding.getRiskBasis(), readStringList(finding.getAssumptions()),
                readStringList(finding.getOpenQuestions()), finding.getSuggestedMitigation(),
                finding.getReviewStatus(), finding.getCreatedAt());
    }

    private List<UUID> readUuidList(String json) {
        List<UUID> values = new ArrayList<>();
        for (String value : readStringList(json)) values.add(UUID.fromString(value));
        return values;
    }

    private List<String> readStringList(String json) {
        try {
            JsonNode root = mapper.readTree(json);
            List<String> values = new ArrayList<>();
            for (JsonNode item : root) values.add(item.asString());
            return values;
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored adversarial finding is invalid", exception);
        }
    }
}
