package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialBriefAiRequestDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import com.briefready.backend.repository.RequirementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.concurrent.CompletableFuture;

@Service
public class AdversarialRunWorker {
    private static final Logger logger = LoggerFactory.getLogger(AdversarialRunWorker.class);
    private final AdversarialRunStateService state;
    private final AiServiceClient ai;
    private final AdversarialIntegrityService integrity;
    private final ObjectMapper mapper;
    private final AdversarialFindingCorrelationService correlation;

    public AdversarialRunWorker(AdversarialRunStateService state, AiServiceClient ai,
            AdversarialIntegrityService integrity, ObjectMapper mapper,
            AdversarialFindingCorrelationService correlation) {
        this.state = state;
        this.ai = ai;
        this.integrity = integrity;
        this.mapper = mapper;
        this.correlation = correlation;
    }

    @Async
    @SuppressWarnings("unchecked")
    public void execute(UUID runId) {
        String content = state.markRunning(runId);
        if (content == null) return;
        List<CompletableFuture<Void>> tasks = List.of("EDGE_CASE", "SECURITY", "FAILURE", "FEASIBILITY")
                .stream().map(analyst -> CompletableFuture.runAsync(() -> executeAnalyst(runId, content, analyst, false)))
                .toList();
        CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).join();
        state.finalizeRun(runId);
        correlation.correlate(runId);
    }

    @Async
    public void retry(UUID runId, String analyst) {
        String content = state.analystStarted(runId, analyst, true);
        if (content == null) return;
        executeAnalyst(runId, content, analyst, true);
        state.finalizeRun(runId);
        correlation.correlate(runId);
    }

    @Async
    public void retryPrepared(UUID runId, String analyst, String snapshot) {
        executeAnalyst(runId, snapshot, analyst, true);
        state.finalizeRun(runId);
        correlation.correlate(runId);
    }

    @SuppressWarnings("unchecked")
    private void executeAnalyst(UUID runId, String content, String analyst, boolean retry) {
        try {
            if (!retry && state.analystStarted(runId, analyst, false) == null) return;
            Map<String, Object> snapshot = mapper.readValue(content, Map.class);
            Set<UUID> requirementIds = requirementIds(snapshot);
            Set<String> contextText = collectText(snapshot);
            AdversarialAiResponseDTO response = ai.analyzeAdversarialBrief(
                    new AdversarialBriefAiRequestDTO(snapshot, analyst));
            AdversarialAiResponseDTO validated = integrity.validate(response, requirementIds, contextText);
            if (validated.findings().stream().anyMatch(item -> !analyst.equals(item.analyst())))
                throw new IllegalArgumentException("Analyst response attribution mismatch");
            state.completeAnalyst(runId, analyst, validated.findings(), response.findings());
        } catch (Exception exception) {
            logger.warn("Adversarial analyst {} failed for run {}", analyst, runId, exception);
            state.failAnalyst(runId, analyst, "Analyst execution failed; retry is available.");
        }
    }

    private Set<UUID> requirementIds(Map<String, Object> context) {
        Object value = context.get("requirements");
        if (!(value instanceof List<?> items)) return Set.of();
        Set<UUID> ids = new HashSet<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> requirement) || requirement.get("id") == null) continue;
            try { ids.add(UUID.fromString(requirement.get("id").toString())); }
            catch (IllegalArgumentException ignored) { }
        }
        return ids;
    }

    private Set<String> collectText(Object value) {
        Set<String> result = new HashSet<>();
        collect(value, result);
        return result;
    }

    private void collect(Object value, Set<String> result) {
        if (value instanceof String text) result.add(text);
        else if (value instanceof Map<?, ?> map) map.values().forEach(item -> collect(item, result));
        else if (value instanceof Iterable<?> items) items.forEach(item -> collect(item, result));
    }
}
