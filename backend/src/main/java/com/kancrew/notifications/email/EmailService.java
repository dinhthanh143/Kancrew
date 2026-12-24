package com.kancrew.notifications.email;

import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.config.EmailProperties;
import com.kancrew.project.ProjectRole;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailProperties emailProperties;
    private final EmailTemplateRenderer templateRenderer;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailProperties emailProperties,
            EmailTemplateRenderer templateRenderer
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.emailProperties = emailProperties;
        this.templateRenderer = templateRenderer;
    }

    public EmailDeliveryResult sendProjectInviteEmail(
            String toEmail,
            String projectName,
            String inviterUsername,
            ProjectRole role,
            String rawToken
    ) {
        if (rawToken == null || rawToken.isBlank()) {
            return EmailDeliveryResult.INVALID_INPUT;
        }
        RenderedEmail rendered = templateRenderer.renderProjectInviteEmail(projectName, inviterUsername, role, rawToken);
        return deliverHtmlEmail("PROJECT_INVITE", toEmail, rendered);
    }

    public EmailDeliveryResult sendVerificationEmail(
            String toEmail,
            String displayName,
            String rawToken
    ) {
        if (rawToken == null || rawToken.isBlank()) {
            return EmailDeliveryResult.INVALID_INPUT;
        }
        RenderedEmail rendered = templateRenderer.renderVerifyEmail(displayName, rawToken);
        return deliverHtmlEmail("VERIFY_EMAIL", toEmail, rendered);
    }

    public EmailDeliveryResult sendPasswordResetEmail(
            String toEmail,
            String displayName,
            String rawToken
    ) {
        if (rawToken == null || rawToken.isBlank()) {
            return EmailDeliveryResult.INVALID_INPUT;
        }
        RenderedEmail rendered = templateRenderer.renderResetPasswordEmail(displayName, rawToken);
        return deliverHtmlEmail("RESET_PASSWORD", toEmail, rendered);
    }

    public EmailDeliveryResult sendOverdueDigestEmail(
            String toEmail,
            String recipientName,
            String projectName,
            UUID projectId,
            List<OverdueTaskItem> overdueTasks
    ) {
        if (projectId == null || overdueTasks == null || overdueTasks.isEmpty()) {
            return EmailDeliveryResult.INVALID_INPUT;
        }
        RenderedEmail rendered = templateRenderer.renderOverdueDigestEmail(recipientName, projectName, projectId, overdueTasks);
        return deliverHtmlEmail("OVERDUE_DIGEST", toEmail, rendered);
    }

    public EmailDeliveryResult sendWeeklyReportEmail(
            String toEmail,
            String recipientName,
            String projectName,
            UUID projectId,
            WeeklyReportResponse report
    ) {
        if (projectId == null || report == null) {
            return EmailDeliveryResult.INVALID_INPUT;
        }
        RenderedEmail rendered = templateRenderer.renderWeeklyReportEmail(recipientName, projectName, projectId, report);
        return deliverHtmlEmail("WEEKLY_REPORT", toEmail, rendered);
    }

    private EmailDeliveryResult deliverHtmlEmail(String templateType, String rawToEmail, RenderedEmail email) {
        String safeTo = sanitizeEmailAddress(rawToEmail);
        if (safeTo == null) {
            log.warn("Skipped email dispatch due to invalid recipient address template={}", templateType);
            return EmailDeliveryResult.INVALID_INPUT;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!emailProperties.isEnabled() || mailSender == null) {
            log.info("Email delivery disabled or mail sender unavailable; template={} recipientDomain={} subject={}",
                    templateType, extractDomain(safeTo), email.subject());
            return EmailDeliveryResult.SKIPPED_DISABLED;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());

            String safeFrom = sanitizeEmailAddress(emailProperties.getFrom());
            if (safeFrom == null) {
                safeFrom = "no-reply@kancrew.app";
            }
            String safeFromName = EmailTemplateRenderer.sanitizeHeader(emailProperties.getFromName());
            helper.setFrom(new InternetAddress(safeFrom, safeFromName.isBlank() ? "Kancrew" : safeFromName, StandardCharsets.UTF_8.name()));
            helper.setTo(safeTo);
            helper.setSubject(EmailTemplateRenderer.sanitizeHeader(email.subject()));
            helper.setText(email.htmlBody(), true);

            mailSender.send(message);
            log.info("Email dispatched successfully template={} recipientDomain={}", templateType, extractDomain(safeTo));
            return EmailDeliveryResult.SENT;
        } catch (MessagingException | UnsupportedEncodingException | RuntimeException ex) {
            log.warn("Failed to dispatch email template={} recipientDomain={} reason={}",
                    templateType, extractDomain(safeTo), ex.getMessage());
            return EmailDeliveryResult.FAILED;
        }
    }

    private static String sanitizeEmailAddress(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.contains("\r") || trimmed.contains("\n") || trimmed.contains("\0") || !trimmed.contains("@")) {
            return null;
        }
        return trimmed;
    }

    private static String extractDomain(String email) {
        int at = email.indexOf('@');
        return (at >= 0 && at + 1 < email.length()) ? email.substring(at + 1) : "unknown";
    }
}
