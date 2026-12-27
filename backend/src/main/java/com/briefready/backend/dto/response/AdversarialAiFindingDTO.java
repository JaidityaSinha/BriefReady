package com.briefready.backend.dto.response;

import java.util.List;
import java.util.UUID;

public record AdversarialAiFindingDTO(
        String tempId,
        String analyst,
        String title,
        String failureScenario,
        List<UUID> affectedRequirementIds,
        List<String> evidence,
        String severity,
        String likelihood,
        Double confidence,
        String priority,
        String riskBasis,
        List<String> assumptions,
        List<String> openQuestions,
        String suggestedMitigation,
        String status) {
}
