package com.briefready.backend.security;

import com.briefready.backend.dto.response.AuthResponse;
import com.briefready.backend.dto.response.UserIdentityResponse;
import com.briefready.backend.entity.AuthSession;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.repository.AuthSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;
    private final AuthSessionRepository sessionRepository;
    private final Clock clock;
    private final Duration tokenTtl;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            AuthSessionRepository sessionRepository,
            Clock clock,
            @Value("${auth.jwt.ttl:PT30M}") Duration tokenTtl) {
        this.jwtEncoder = jwtEncoder;
        this.sessionRepository = sessionRepository;
        this.clock = clock;
        this.tokenTtl = tokenTtl;
        if (tokenTtl.isZero() || tokenTtl.isNegative()) {
            throw new IllegalArgumentException("JWT TTL must be positive");
        }
    }

    @Transactional
    public AuthResponse issue(UserAccount user) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(tokenTtl);
        UUID sessionId = UUID.randomUUID();

        sessionRepository.save(AuthSession.builder()
                .id(sessionId)
                .user(user)
                .expiresAt(LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
                .createdAt(LocalDateTime.ofInstant(issuedAt, ZoneOffset.UTC))
                .build());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("briefready")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getId().toString())
                .id(sessionId.toString())
                .claim("email", user.getEmail())
                .build();
        String accessToken = jwtEncoder.encode(
                JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(), claims
                )
        ).getTokenValue();

        return new AuthResponse(
                accessToken,
                "Bearer",
                expiresAt,
                new UserIdentityResponse(
                        user.getId(), user.getEmail(), user.getDisplayName()
                )
        );
    }

    public Instant now() {
        return clock.instant();
    }
}
