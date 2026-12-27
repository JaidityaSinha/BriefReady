package com.briefready.backend.service;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.dto.response.AdversarialAiFindingDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.entity.AdversarialAnalystExecution;
import com.briefready.backend.enums.AdversarialAnalystStatus;
import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.enums.AdversarialReviewStatus;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.AdversarialFindingRepository;
import com.briefready.backend.repository.AdversarialRunRepository;
import com.briefready.backend.repository.AdversarialAnalystExecutionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class AdversarialRunStateService {
    private final AdversarialRunRepository runs;
    private final AdversarialFindingRepository findings;
    private final ObjectMapper mapper;
    private final AdversarialAnalystExecutionRepository analysts;

    public AdversarialRunStateService(AdversarialRunRepository runs,
            AdversarialFindingRepository findings, ObjectMapper mapper,
            AdversarialAnalystExecutionRepository analysts) {
        this.runs = runs;
        this.findings = findings;
        this.mapper = mapper;
        this.analysts = analysts;
    }

    @Transactional
    public String markRunning(UUID runId) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.PENDING) return null;
        run.setStatus(AdversarialRunStatus.RUNNING);
        run.setStartedAt(UtcDateTime.now());
        runs.save(run);
        return run.getContextSnapshot();
    }

    @Transactional
    public String analystStarted(UUID runId, String analyst, boolean retry) {
        AdversarialRun run = run(runId);
        AdversarialAnalystExecution execution = analysts.findByRunIdAndAnalyst(runId, analyst)
                .orElseThrow(() -> new ResourceNotFoundException("Analyst execution not found"));
        if (retry && execution.getStatus() != AdversarialAnalystStatus.FAILED) return null;
        if (!retry && execution.getStatus() != AdversarialAnalystStatus.PENDING) return null;
        execution.setStatus(AdversarialAnalystStatus.RUNNING);
        execution.setAttempts(execution.getAttempts() + 1);
        execution.setStartedAt(UtcDateTime.now());
        execution.setCompletedAt(null);
        execution.setFailureMessage(null);
        run.setStatus(AdversarialRunStatus.RUNNING);
        if (run.getStartedAt() == null) run.setStartedAt(UtcDateTime.now());
        return run.getContextSnapshot();
    }

    @Transactional
    public void complete(UUID runId, List<AdversarialAiFindingDTO> results,
            List<AdversarialAiFindingDTO> originalResults) {
        persistFindings(runId, results, originalResults);
        AdversarialRun run = run(runId);
        run.setStatus(AdversarialRunStatus.COMPLETED);
        run.setCompletedAt(UtcDateTime.now());
        run.setFailureMessage(null);
    }

    private void persistFindings(UUID runId, List<AdversarialAiFindingDTO> results,
            List<AdversarialAiFindingDTO> originalResults) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.RUNNING) return;
        java.util.Map<String, AdversarialAiFindingDTO> originalById = originalResults.stream()
                .collect(java.util.stream.Collectors.toMap(
                        AdversarialAiFindingDTO::tempId, item -> item, (first, ignored) -> first));
        List<AdversarialFinding> saved = results.stream().map(item -> AdversarialFinding.builder()
                .run(run).aiTempId(item.analyst() + "-" + item.tempId()).analyst(item.analyst()).title(item.title())
                .failureScenario(item.failureScenario()).severity(item.severity())
                .likelihood(item.likelihood()).confidence(item.confidence()).priority(item.priority())
                .riskBasis(item.riskBasis()).affectedRequirementIds(json(item.affectedRequirementIds()))
                .evidence(json(item.evidence())).assumptions(json(item.assumptions()))
                .openQuestions(json(item.openQuestions())).suggestedMitigation(item.suggestedMitigation())
                .originalOutput(json(List.of(originalById.getOrDefault(item.tempId(), item))))
                .analysts(json(List.of(item.analyst())))
                .reviewStatus(AdversarialReviewStatus.PENDING).build()).toList();
        findings.saveAll(saved);
    }

    @Transactional
    public void completeAnalyst(UUID runId, String analyst, List<AdversarialAiFindingDTO> results,
            List<AdversarialAiFindingDTO> originalResults) {
        persistFindings(runId, results, originalResults);
        analysts.findByRunIdAndAnalyst(runId, analyst).ifPresent(execution -> {
            execution.setStatus(AdversarialAnalystStatus.COMPLETED);
            execution.setCompletedAt(UtcDateTime.now());
            execution.setFailureMessage(null);
        });
    }

    @Transactional
    public void fail(UUID runId) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.RUNNING
                && run.getStatus() != AdversarialRunStatus.PENDING) return;
        run.setStatus(AdversarialRunStatus.FAILED);
        run.setCompletedAt(UtcDateTime.now());
        run.setFailureMessage("Adversarial analysis failed. Start a new run to retry.");
        runs.save(run);
    }

    @Transactional
    public void failAnalyst(UUID runId, String analyst, String message) {
        analysts.findByRunIdAndAnalyst(runId, analyst).ifPresent(execution -> {
            execution.setStatus(AdversarialAnalystStatus.FAILED);
            execution.setCompletedAt(UtcDateTime.now());
            execution.setFailureMessage(message);
            try {
                var prior = mapper.readTree(execution.getRetryHistory());
                var history = mapper.createArrayNode();
                prior.forEach(history::add);
                history.addObject().put("attempt", execution.getAttempts())
                        .put("failedAt", UtcDateTime.now().toString()).put("message", message);
                execution.setRetryHistory(mapper.writeValueAsString(history));
            } catch (JacksonException exception) {
                execution.setRetryHistory("[]");
            }
        });
    }

    @Transactional
    public void finalizeRun(UUID runId) {
        AdversarialRun run = run(runId);
        List<AdversarialAnalystExecution> states = analysts.findByRunIdOrderByAnalystAsc(runId);
        if (states.isEmpty() || states.stream().anyMatch(item ->
                item.getStatus() == AdversarialAnalystStatus.PENDING
                        || item.getStatus() == AdversarialAnalystStatus.RUNNING)) return;
        long success = states.stream().filter(item -> item.getStatus() == AdversarialAnalystStatus.COMPLETED).count();
        long failed = states.stream().filter(item -> item.getStatus() == AdversarialAnalystStatus.FAILED).count();
        if (success + failed != states.size()) return;
        run.setStatus(success == states.size() ? AdversarialRunStatus.COMPLETED
                : success > 0 ? AdversarialRunStatus.PARTIALLY_COMPLETED : AdversarialRunStatus.FAILED);
        run.setCompletedAt(UtcDateTime.now());
        run.setFailureMessage(failed == 0 ? null : "One or more analysts failed; retry is available for failed analysts.");
    }

    private AdversarialRun run(UUID id) {
        return runs.findById(id).orElseThrow(() -> new ResourceNotFoundException("Adversarial run not found"));
    }

    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JacksonException exception) { throw new IllegalStateException("Could not serialize adversarial finding", exception); }
    }
}
