package com.briefready.backend.service;

import com.briefready.backend.repository.AuthSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class AuthSessionService {

    private final AuthSessionRepository sessionRepository;
    private final Clock clock;

    public AuthSessionService(AuthSessionRepository sessionRepository, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    @Transactional
    public void revoke(UUID sessionId, UUID userId) {
        sessionRepository.findById(sessionId).ifPresent(session -> {
            if (session.getUser().getId().equals(userId)
                    && session.getRevokedAt() == null) {
                session.setRevokedAt(LocalDateTime.ofInstant(
                        clock.instant(), ZoneOffset.UTC
                ));
                sessionRepository.save(session);
            }
        });
    }
}
