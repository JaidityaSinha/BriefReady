package com.briefready.backend.dto.request;
import com.briefready.backend.enums.AdversarialReviewStatus;
import jakarta.validation.constraints.NotNull;
public record AdversarialFindingReviewRequest(@NotNull AdversarialReviewStatus status, String resolution,
        String severity, String likelihood) {}
