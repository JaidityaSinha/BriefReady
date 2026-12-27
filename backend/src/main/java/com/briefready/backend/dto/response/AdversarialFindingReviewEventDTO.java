package com.briefready.backend.dto.response;
import java.time.LocalDateTime;
import java.util.UUID;
public record AdversarialFindingReviewEventDTO(UUID id, UUID actorUserId, String actorEmail,
        String status, String resolution, LocalDateTime createdAt) {}
