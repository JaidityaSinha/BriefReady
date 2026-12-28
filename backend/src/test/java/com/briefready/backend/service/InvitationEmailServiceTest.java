package com.briefready.backend.service;

import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.InvitationDeliveryException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InvitationEmailServiceTest {
    private final ObjectProvider<JavaMailSender> mailSenders = mock(ObjectProvider.class);
    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private InvitationEmailService service;

    @BeforeEach
    void setUp() {
        when(mailSenders.getIfAvailable()).thenReturn(mailSender);
        service = new InvitationEmailService(mailSenders, "smtp.example.com", "no-reply@briefready.in");
    }

    @Test
    void sendsProfessionalInvitationEmail() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);

        service.sendInvitation("recipient@example.com", "Project One", "Alex", ProjectRole.VIEWER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token");

        verify(mailSender).send(message);
        assertEquals("You've been invited to collaborate on Project One", message.getSubject());
        assertEquals("recipient@example.com", message.getAllRecipients()[0].toString());
        assertNotNull(message.getContent());
    }

    @Test
    void reportsProviderFailureWithoutClaimingDelivery() {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(message);

        assertThrows(InvitationDeliveryException.class, () -> service.sendInvitation(
                "recipient@example.com", "Project One", "Alex", ProjectRole.DEVELOPER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token"));
    }

    @Test
    void rejectsMissingEmailConfiguration() {
        InvitationEmailService unconfigured = new InvitationEmailService(mailSenders, "", "");

        assertThrows(InvitationDeliveryException.class, () -> unconfigured.sendInvitation(
                "recipient@example.com", "Project One", "Alex", ProjectRole.DEVELOPER,
                LocalDateTime.of(2027, 1, 5, 12, 0), "https://briefready.in/invite?token=secure-token"));
        verifyNoInteractions(mailSender);
    }
}