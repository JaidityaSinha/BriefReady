package com.briefready.backend.dto.response;

import com.briefready.backend.enums.AdversarialRunStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record AdversarialRunResponseDTO(
        UUID id,
        UUID projectId,
        UUID createdByUserId,
        UUID briefVersionId,
        Integer briefVersionNumber,
        AdversarialRunStatus status,
        String contextSnapshot,
        String contentHash,
        LocalDateTime createdAt,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        String failureMessage,
        boolean stale,
        String staleReason,
        LocalDateTime staleAt,
        List<AdversarialAnalystExecutionDTO> analysts,
        List<AdversarialFindingResponseDTO> findings) {
}
