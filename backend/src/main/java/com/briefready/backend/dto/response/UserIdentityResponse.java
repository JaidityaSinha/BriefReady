package com.briefready.backend.dto.response;

import java.util.UUID;

public record UserIdentityResponse(UUID id, String email, String displayName) {
}
