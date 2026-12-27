package com.briefready.backend.dto.response;

import com.briefready.backend.enums.AdversarialReviewStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record AdversarialFindingResponseDTO(
        UUID id,
        UUID runId,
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
        AdversarialReviewStatus reviewStatus,
        String resolution,
        UUID resolutionBriefVersionId,
        UUID resolutionActorUserId,
        LocalDateTime resolutionAt,
        List<String> analysts,
        List<String> originalOutputs,
        LocalDateTime createdAt) {
}
