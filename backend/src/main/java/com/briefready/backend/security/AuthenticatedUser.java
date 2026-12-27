package com.briefready.backend.security;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id, String email, String displayName, UUID sessionId) {
}
