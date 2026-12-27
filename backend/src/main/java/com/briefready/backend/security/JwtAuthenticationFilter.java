package com.briefready.backend.security;

import com.briefready.backend.entity.AuthSession;
import com.briefready.backend.repository.AuthSessionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtDecoder jwtDecoder;
    private final AuthSessionRepository sessionRepository;
    private final Clock clock;

    public JwtAuthenticationFilter(
            JwtDecoder jwtDecoder,
            AuthSessionRepository sessionRepository,
            Clock clock) {
        this.jwtDecoder = jwtDecoder;
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Jwt jwt = jwtDecoder.decode(authorization.substring(7).trim());
            UUID userId = UUID.fromString(jwt.getSubject());
            UUID sessionId = UUID.fromString(jwt.getId());
            AuthSession session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new InvalidBearerTokenException());
            LocalDateTime now = LocalDateTime.ofInstant(
                    clock.instant(), ZoneOffset.UTC
            );
            if (!session.getUser().getId().equals(userId)
                    || session.getRevokedAt() != null
                    || !session.getExpiresAt().isAfter(now)) {
                throw new InvalidBearerTokenException();
            }

            AuthenticatedUser principal = new AuthenticatedUser(
                    userId,
                    session.getUser().getEmail(),
                    session.getUser().getDisplayName(),
                    sessionId
            );
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            AuthorityUtils.createAuthorityList("ROLE_USER")
                    )
            );
        } catch (JwtException | IllegalArgumentException
                 | InvalidBearerTokenException exception) {
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"INVALID_TOKEN\",\"message\":\"The access token is invalid or expired.\"}"
            );
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static final class InvalidBearerTokenException extends RuntimeException {
    }
}
