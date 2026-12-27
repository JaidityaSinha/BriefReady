package com.briefready.backend.dto.request;
import com.briefready.backend.enums.AdversarialReviewStatus;
import jakarta.validation.constraints.NotNull;
public record AdversarialFindingReviewRequest(@NotNull AdversarialReviewStatus status, String resolution,
        String severity, String likelihood, String explanation, boolean responseOnly) {
    public AdversarialFindingReviewRequest(AdversarialReviewStatus status, String resolution,
            String severity, String likelihood) {
        this(status, resolution, severity, likelihood, null, false);
    }

    public AdversarialFindingReviewRequest(AdversarialReviewStatus status, String resolution,
            String severity, String likelihood, String explanation) {
        this(status, resolution, severity, likelihood, explanation, false);
    }
}
