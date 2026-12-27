package com.briefready.backend.dto.request;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
public record AdversarialResolutionBatchRequest(@NotEmpty List<@Valid Item> resolutions) {
    public record Item(@NotNull UUID findingId,@NotBlank String resolution) {}
}
