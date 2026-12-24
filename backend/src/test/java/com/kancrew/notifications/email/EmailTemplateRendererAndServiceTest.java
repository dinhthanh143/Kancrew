package com.kancrew.notifications.email;

import com.kancrew.ai.WeeklyReportTriggerType;
import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.config.EmailProperties;
import com.kancrew.project.ProjectRole;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailTemplateRendererAndServiceTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    private EmailProperties props;
    private EmailTemplateRenderer renderer;
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        props = new EmailProperties();
        props.setEnabled(true);
        props.setFrom("no-reply@kancrew.app");
        props.setFromName("Kancrew Bot");
        props.setFrontendUrl("https://app.kancrew.vn/");
        renderer = new EmailTemplateRenderer(props);
        emailService = new EmailService(mailSenderProvider, props, renderer);
    }

    @Test
    void rendersAllFiveTemplatesSafelyAndEscapesUntrustedHtml() {
        UUID projectId = UUID.randomUUID();

        RenderedEmail invite = renderer.renderProjectInviteEmail(
                "Alpha <script>alert(1)</script>",
                "owner1",
                ProjectRole.MEMBER,
                "tok+1/2=3"
        );
        assertThat(invite.subject()).contains("[Kancrew]").doesNotContain("\n");
        assertThat(invite.htmlBody())
                .contains("https://app.kancrew.vn/invite/tok%2B1%2F2%3D3")
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                .doesNotContain("<script>");

        RenderedEmail verify = renderer.renderVerifyEmail("<b>Thanh</b>", "v-tok");
        assertThat(verify.htmlBody())
                .contains("https://app.kancrew.vn/verify-email?token=v-tok")
                .contains("&lt;b&gt;Thanh&lt;/b&gt;")
                .doesNotContain("<b>Thanh</b>");

        RenderedEmail reset = renderer.renderResetPasswordEmail("Thanh", "r-tok");
        assertThat(reset.htmlBody())
                .contains("https://app.kancrew.vn/reset-password?token=r-tok")
                .contains("30 phút");

        RenderedEmail overdue = renderer.renderOverdueDigestEmail(
                "Nam",
                "Sprint 1",
                projectId,
                List.of(new OverdueTaskItem("KAN-12", "<img src=x onerror=alert(1)>", Instant.now(), "hoangnam"))
        );
        assertThat(overdue.subject()).contains("1 công việc quá hạn");
        assertThat(overdue.htmlBody())
                .contains("KAN-12")
                .contains("&lt;img src=x onerror=alert(1)&gt;")
                .contains("https://app.kancrew.vn/projects/" + projectId + "/board");

        WeeklyReportResponse report = new WeeklyReportResponse(
                UUID.randomUUID(),
                projectId,
                LocalDate.of(2026, 12, 14),
                LocalDate.of(2026, 12, 21),
                WeeklyReportTriggerType.SCHEDULED,
                "system-cron",
                Instant.now(),
                new WeeklyReportDeterministicMetrics(20, 12, 85, 2, 1, 1.5),
                new WeeklyReportAiSummary(
                        "Tiến độ ổn định & cần xử lý 1 thẻ blocked.",
                        List.of("Cột Review vượt WIP"),
                        List.of("KAN-12 trễ hạn"),
                        List.of("Hoàn tất sprint backlog")
                ),
                false,
                null,
                0L
        );
        RenderedEmail weekly = renderer.renderWeeklyReportEmail("Thanh", "Kancrew Core", projectId, report);
        assertThat(weekly.subject()).contains("Báo cáo tuần");
        assertThat(weekly.htmlBody())
                .contains("12 / 20 task")
                .contains("85%")
                .contains("1.5 ngày")
                .contains("Tiến độ ổn định");
    }

    @Test
    void sendsMimeMessageWhenEnabledAndSkipsCleanlyWhenDisabledOrInvalid() {
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        EmailDeliveryResult ok = emailService.sendVerificationEmail("user@kancrew.vn", "User", "tok-abc");
        assertThat(ok).isEqualTo(EmailDeliveryResult.SENT);
        verify(mailSender).send(mime);

        // Header injection attempt rejected cleanly
        EmailDeliveryResult badHeader = emailService.sendPasswordResetEmail("bad@kancrew.vn\r\nBcc:evil@x.com", "Bad", "tok");
        assertThat(badHeader).isEqualTo(EmailDeliveryResult.INVALID_INPUT);

        // Mail disabled skips SMTP call
        props.setEnabled(false);
        EmailDeliveryResult skipped = emailService.sendProjectInviteEmail("user@kancrew.vn", "Proj", "inviter", ProjectRole.MEMBER, "tok");
        assertThat(skipped).isEqualTo(EmailDeliveryResult.SKIPPED_DISABLED);

        // SMTP error caught safely without throwing exception
        props.setEnabled(true);
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(mime);
        EmailDeliveryResult failed = emailService.sendPasswordResetEmail("user@kancrew.vn", "User", "tok-2");
        assertThat(failed).isEqualTo(EmailDeliveryResult.FAILED);
        verify(mailSender, never()).send((MimeMessage) null);
    }
}
