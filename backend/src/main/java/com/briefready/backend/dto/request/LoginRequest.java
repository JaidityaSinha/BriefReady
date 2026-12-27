package com.briefready.backend.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

import java.nio.charset.StandardCharsets;

public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
) {

    public LoginRequest {
        if (email != null) {
            email = email.trim();
        }
    }

    @AssertTrue(message = "password must be at most 72 UTF-8 bytes")
    public boolean isPasswordWithinBcryptLimit() {
        return password == null
                || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
