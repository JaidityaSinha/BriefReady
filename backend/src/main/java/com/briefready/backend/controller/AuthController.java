package com.briefready.backend.controller;

import com.briefready.backend.dto.request.LoginRequest;
import com.briefready.backend.dto.request.RegisterRequest;
import com.briefready.backend.dto.response.AuthResponse;
import com.briefready.backend.dto.response.UserIdentityResponse;
import com.briefready.backend.security.AuthenticatedUser;
import com.briefready.backend.service.AuthService;
import com.briefready.backend.service.AuthSessionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthSessionService sessionService;

    public AuthController(
            AuthService authService,
            AuthSessionService sessionService) {
        this.authService = authService;
        this.sessionService = sessionService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserIdentityResponse me(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return new UserIdentityResponse(
                user.id(), user.email(), user.displayName()
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal AuthenticatedUser user) {
        sessionService.revoke(user.sessionId(), user.id());
        return ResponseEntity.noContent().build();
    }
}
