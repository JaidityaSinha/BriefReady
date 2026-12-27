package com.briefready.backend.controller;

import com.briefready.backend.repository.AuthSessionRepository;
import com.briefready.backend.repository.UserAccountRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:briefready-auth-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "ai.service.base-url=http://localhost:8001",
        "auth.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@AutoConfigureMockMvc
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private AuthSessionRepository sessionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void clearAccountsAndSessions() {
        sessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registrationNormalizesEmailHashesPasswordAndReturnsBearerToken()
            throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"  PERSON@EXAMPLE.COM ","password":"correct horse battery staple","displayName":" Person "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("person@example.com"))
                .andReturn().getResponse().getContentAsString();

        var user = userRepository.findByEmail("person@example.com").orElseThrow();
        assertNotEquals("correct horse battery staple", user.getPasswordHash());
        assertTrue(user.getPasswordHash().startsWith("$2a$12$"));
        assertEquals(1, sessionRepository.count());
        assertFalse(response.contains("passwordHash"));
        String token = objectMapper.readTree(response).get("accessToken").asText();
        var claims = jwtDecoder.decode(token).getClaims();
        assertNotNull(claims.get("jti"));
        assertNull(claims.get("roles"));
        assertNull(claims.get("projectRoles"));
    }

    @Test
    void duplicateRegistrationAndInvalidCredentialsAreRejected()
            throws Exception {
        String registration = """
                {"email":"person@example.com","password":"correct horse battery staple","displayName":"Person"}
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"incorrect password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"));
    }

    @Test
    void loginCreatesSessionAndLogoutRevokesTheAccessToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"correct horse battery staple","displayName":"Person"}
                                """))
                .andExpect(status().isCreated());

        String loginResponse = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"PERSON@example.com","password":"correct horse battery staple"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(loginResponse)
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("person@example.com"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        assertTrue(sessionRepository.findAll().stream()
                .anyMatch(session -> session.getRevokedAt() != null));
    }

    @Test
    void authenticatedEndpointsRejectMissingOrMalformedTokens() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationRejectsPasswordsThatExceedBcryptUtf8Limit()
            throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"person@example.com","password":"😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀","displayName":"Person"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
