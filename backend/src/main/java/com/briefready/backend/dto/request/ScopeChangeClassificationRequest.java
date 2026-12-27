package com.briefready.backend.dto.request;

import com.briefready.backend.enums.ScopeChangeType;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ScopeChangeClassificationRequest(
        @NotNull ScopeChangeType changeType,
        @NotNull List<UUID> affectedRequirementIds) {
}
