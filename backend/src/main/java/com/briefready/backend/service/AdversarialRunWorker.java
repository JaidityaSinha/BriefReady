package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialBriefAiRequestDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import com.briefready.backend.repository.RequirementRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

@Service
public class AdversarialRunWorker {
    private final AdversarialRunStateService state;
    private final AiServiceClient ai;
    private final AdversarialIntegrityService integrity;
    private final ObjectMapper mapper;

    public AdversarialRunWorker(AdversarialRunStateService state, AiServiceClient ai,
            AdversarialIntegrityService integrity, ObjectMapper mapper) {
        this.state = state;
        this.ai = ai;
        this.integrity = integrity;
        this.mapper = mapper;
    }

    @Async
    @SuppressWarnings("unchecked")
    public void execute(UUID runId) {
        try {
            String content = state.markRunning(runId);
            if (content == null) return;
            Map<String, Object> snapshot = mapper.readValue(content, Map.class);
            Set<UUID> requirementIds = requirementIds(snapshot);
            Set<String> contextText = collectText(snapshot);
            AdversarialAiResponseDTO response = ai.analyzeAdversarialBrief(
                    new AdversarialBriefAiRequestDTO(snapshot));
            AdversarialAiResponseDTO validated = integrity.validate(response, requirementIds, contextText);
            state.complete(runId, validated.findings(), response.findings());
        } catch (Exception exception) {
            state.fail(runId);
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
