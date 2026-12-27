package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialAiFindingDTO;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.enums.AdversarialReviewStatus;
import com.briefready.backend.exception.ResourceNotFoundException;
import com.briefready.backend.repository.AdversarialFindingRepository;
import com.briefready.backend.repository.AdversarialRunRepository;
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

    public AdversarialRunStateService(AdversarialRunRepository runs,
            AdversarialFindingRepository findings, ObjectMapper mapper) {
        this.runs = runs;
        this.findings = findings;
        this.mapper = mapper;
    }

    @Transactional
    public String markRunning(UUID runId) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.PENDING) return null;
        run.setStatus(AdversarialRunStatus.RUNNING);
        run.setStartedAt(LocalDateTime.now());
        runs.save(run);
        return run.getContextSnapshot();
    }

    @Transactional
    public void complete(UUID runId, List<AdversarialAiFindingDTO> results,
            List<AdversarialAiFindingDTO> originalResults) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.RUNNING) return;
        java.util.Map<String, AdversarialAiFindingDTO> originalById = originalResults.stream()
                .collect(java.util.stream.Collectors.toMap(
                        AdversarialAiFindingDTO::tempId, item -> item, (first, ignored) -> first));
        List<AdversarialFinding> saved = results.stream().map(item -> AdversarialFinding.builder()
                .run(run).aiTempId(item.tempId()).analyst(item.analyst()).title(item.title())
                .failureScenario(item.failureScenario()).severity(item.severity())
                .likelihood(item.likelihood()).confidence(item.confidence()).priority(item.priority())
                .riskBasis(item.riskBasis()).affectedRequirementIds(json(item.affectedRequirementIds()))
                .evidence(json(item.evidence())).assumptions(json(item.assumptions()))
                .openQuestions(json(item.openQuestions())).suggestedMitigation(item.suggestedMitigation())
                .originalOutput(json(originalById.getOrDefault(item.tempId(), item)))
                .reviewStatus(AdversarialReviewStatus.PENDING).build()).toList();
        findings.saveAll(saved);
        run.setStatus(AdversarialRunStatus.COMPLETED);
        run.setCompletedAt(LocalDateTime.now());
        run.setFailureMessage(null);
        runs.save(run);
    }

    @Transactional
    public void fail(UUID runId) {
        AdversarialRun run = run(runId);
        if (run.getStatus() != AdversarialRunStatus.RUNNING
                && run.getStatus() != AdversarialRunStatus.PENDING) return;
        run.setStatus(AdversarialRunStatus.FAILED);
        run.setCompletedAt(LocalDateTime.now());
        run.setFailureMessage("Adversarial analysis failed. Start a new run to retry.");
        runs.save(run);
    }

    private AdversarialRun run(UUID id) {
        return runs.findById(id).orElseThrow(() -> new ResourceNotFoundException("Adversarial run not found"));
    }

    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JacksonException exception) { throw new IllegalStateException("Could not serialize adversarial finding", exception); }
    }
}
