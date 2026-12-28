package com.briefready.backend.service;

import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.exception.InvitationDeliveryException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class InvitationEmailService {
    private static final Logger log = LoggerFactory.getLogger(InvitationEmailService.class);
    private static final DateTimeFormatter EXPIRY_FORMAT =
            DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' h:mm a 'UTC'");

    private final ObjectProvider<JavaMailSender> mailSenders;
    private final String smtpHost;
    private final String fromAddress;

    public InvitationEmailService(ObjectProvider<JavaMailSender> mailSenders,
                                  @Value("${spring.mail.host:}") String smtpHost,
                                  @Value("${invitation.email.from:}") String fromAddress) {
        this.mailSenders = mailSenders;
        this.smtpHost = smtpHost;
        this.fromAddress = fromAddress;
    }

    public void sendInvitation(String recipient, String projectName, String inviterName,
                               ProjectRole role, LocalDateTime expiresAt, String acceptanceUrl) {
        if (!StringUtils.hasText(smtpHost) || !StringUtils.hasText(fromAddress)) {
            log.error("Invitation email not configured: smtpHostSet={}, fromAddressSet={}",
                    StringUtils.hasText(smtpHost), StringUtils.hasText(fromAddress));
            throw new InvitationDeliveryException(
                    "Invitation email is not configured. Configure SMTP_HOST and INVITATION_FROM_EMAIL.");
        }
        JavaMailSender mailSender = mailSenders.getIfAvailable();
        if (mailSender == null) {
            log.error("Invitation email not configured: no JavaMailSender bean available");
            throw new InvitationDeliveryException(
                    "Invitation email is not configured. Configure the SMTP environment variables.");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            String safeProjectName = escapeHtml(projectName);
            String safeInviterName = escapeHtml(inviterName);
            String roleName = roleLabel(role);
            String expiry = EXPIRY_FORMAT.format(expiresAt);
            String subjectProjectName = projectName.replaceAll("[\\r\\n]+", " ").trim();
            helper.setFrom(fromAddress);
            helper.setTo(recipient);
            helper.setSubject("You've been invited to collaborate on " + subjectProjectName);
            helper.setText(
                    "Hi,\n\n" + inviterName + " invited you to collaborate on " + projectName
                            + " as a " + roleName + ". Accept your invitation by " + expiry + ":\n"
                            + acceptanceUrl + "\n\nBriefReady",
                    """
                            <div style="margin:0;background:#f5f6f8;padding:36px 16px;font-family:Arial,Helvetica,sans-serif;color:#20242b">
                              <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e7ec;border-radius:14px;overflow:hidden">
                                <div style="padding:24px 30px;border-bottom:1px solid #edf0f3;font-size:18px;font-weight:700;color:#20242b">BriefReady</div>
                                <div style="padding:30px">
                                  <p style="margin:0 0 12px;color:#68707c;font-size:13px">PROJECT INVITATION</p>
                                  <h1 style="margin:0 0 16px;font-size:24px;line-height:1.3">You're invited to collaborate</h1>
                                  <p style="margin:0 0 22px;line-height:1.6">%s invited you to join <strong>%s</strong> as a <strong>%s</strong>.</p>
                                  <p style="margin:0 0 24px;color:#68707c;font-size:14px">This invitation expires %s.</p>
                                  <a href="%s" style="display:inline-block;padding:12px 18px;border-radius:8px;background:#243b64;color:#ffffff;text-decoration:none;font-weight:600">View invitation</a>
                                  <p style="margin:24px 0 7px;color:#68707c;font-size:12px">If the button doesn't work, copy this link:</p>
                                  <p style="margin:0;word-break:break-all;font-size:12px"><a href="%s" style="color:#243b64">%s</a></p>
                                </div>
                                <div style="padding:16px 30px;background:#fafbfc;color:#858c96;font-size:12px">BriefReady · Clarity before commitment.</div>
                              </div>
                            </div>
                            """.formatted(safeInviterName, safeProjectName, escapeHtml(roleName),
                            escapeHtml(expiry), escapeHtml(acceptanceUrl),
                            escapeHtml(acceptanceUrl), escapeHtml(acceptanceUrl)));
            mailSender.send(message);
        } catch (MessagingException | RuntimeException exception) {
            if (exception instanceof InvitationDeliveryException deliveryException) {
                throw deliveryException;
            }
            log.error("Invitation email delivery failed for project '{}' via host '{}': {}",
                    projectName, smtpHost, exception.toString(), exception);
            throw new InvitationDeliveryException(
                    "The invitation email could not be delivered. Please try again later.", exception);
        }
    }

    private String roleLabel(ProjectRole role) {
        return switch (role) {
            case PROJECT_MANAGER -> "Project Manager";
            case DEVELOPER -> "Developer";
            case VIEWER -> "Viewer";
            case OWNER -> "Owner";
        };
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}