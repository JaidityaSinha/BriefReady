package com.briefready.backend.dto.response;
import com.briefready.backend.enums.AdversarialAnalystStatus;
import java.time.LocalDateTime;
public record AdversarialAnalystExecutionDTO(String analyst, AdversarialAnalystStatus status,
        Integer attempts, String failureMessage, String retryHistory,
        LocalDateTime startedAt, LocalDateTime completedAt) {}
