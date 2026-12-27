package com.briefready.backend.repository;

import com.briefready.backend.entity.AuthSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    @Override
    @EntityGraph(attributePaths = "user")
    Optional<AuthSession> findById(UUID id);
}
