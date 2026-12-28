package com.briefready.backend.service;

import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.InvitationDeliveryException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class InvitationEmailServiceTest {
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestAuthorization = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final AtomicReference<String> responseBody = new AtomicReference<>("{}");
    private HttpServer server;
    private InvitationEmailService service;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/emails", exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus.get(), body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        service = new InvitationEmailService("re_test_key", "http://localhost:" + server.getAddress().getPort(),
                "no-reply@briefready.in");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void sendsProfessionalInvitationEmailThroughResendApi() {
        service.sendInvitation("recipient@example.com", "Project <One>", "Alex & Co", ProjectRole.VIEWER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token");

        assertEquals("POST", requestMethod.get());
        assertEquals("Bearer re_test_key", requestAuthorization.get());
        assertTrue(requestBody.get().contains("\"from\":\"no-reply@briefready.in\""));
        assertTrue(requestBody.get().contains("\"to\":[\"recipient@example.com\"]"));
        assertTrue(requestBody.get().contains("You've been invited to collaborate on Project <One>"));
        assertTrue(requestBody.get().contains("Alex &amp; Co"));
        assertTrue(requestBody.get().contains("Project &lt;One&gt;"));
        assertTrue(requestBody.get().contains("<strong>Viewer</strong>"));
        assertTrue(requestBody.get().contains("Accept your invitation by"));
    }

    @Test
    void reportsApiFailureWithoutClaimingDelivery() {
        responseStatus.set(422);
        responseBody.set("{\"message\":\"provider failure\"}");

        InvitationDeliveryException exception = assertThrows(InvitationDeliveryException.class, () -> service.sendInvitation(
                "recipient@example.com", "Project One", "Alex", ProjectRole.DEVELOPER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token"));

        assertEquals("The invitation email could not be delivered. Please try again later.", exception.getMessage());
        assertInstanceOf(RestClientResponseException.class, exception.getCause());
        RestClientResponseException cause = (RestClientResponseException) exception.getCause();
        assertEquals(422, cause.getStatusCode().value());
        assertEquals("{\"message\":\"provider failure\"}", cause.getResponseBodyAsString());
    }

    @Test
    void rejectsMissingEmailConfiguration() {
        InvitationEmailService unconfigured = new InvitationEmailService("", "http://localhost", "");

        InvitationDeliveryException exception = assertThrows(InvitationDeliveryException.class, () -> unconfigured.sendInvitation(
                "recipient@example.com", "Project One", "Alex", ProjectRole.DEVELOPER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token"));
        assertEquals("Invitation email is not configured. Configure RESEND_API_KEY and INVITATION_FROM_EMAIL.",
                exception.getMessage());
        assertNull(requestMethod.get());
    }
}