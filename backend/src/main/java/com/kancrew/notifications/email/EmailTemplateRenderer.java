package com.kancrew.notifications.email;

import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.config.EmailProperties;
import com.kancrew.project.ProjectRole;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Component
public class EmailTemplateRenderer {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VN_ZONE);
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(VN_ZONE);
    private static final int MAX_LIST_ITEMS = 12;

    private final EmailProperties emailProperties;

    public EmailTemplateRenderer(EmailProperties emailProperties) {
        this.emailProperties = emailProperties;
    }

    public RenderedEmail renderProjectInviteEmail(
            String projectName,
            String inviterUsername,
            ProjectRole role,
            String rawToken
    ) {
        String safeProject = escOrDefault(projectName, "Kancrew Project");
        String safeInviter = escOrDefault(inviterUsername, "Quản trị viên");
        String roleLabel = role != null ? role.name() : ProjectRole.MEMBER.name();
        String inviteUrl = baseFrontendUrl() + "/invite/" + urlEncode(rawToken);

        String subject = sanitizeHeader("[Kancrew] Lời mời tham gia dự án " + plainOrDefault(projectName, "Kancrew Project"));
        String body = """
                <p style="margin:0 0 12px;color:#2C1E16;font-size:15px;line-height:1.6;">
                  <strong>@%s</strong> vừa mời bạn tham gia bảng Kanban <strong>%s</strong> với vai trò <strong>%s</strong>.
                </p>
                <p style="margin:0 0 16px;color:#6B5848;font-size:14px;line-height:1.6;">
                  Nhấn nút bên dưới để xem chi tiết và xác nhận tham gia. Liên kết mời có hiệu lực trong <strong>7 ngày</strong>.
                </p>
                """.formatted(safeInviter, safeProject, HtmlUtils.htmlEscape(roleLabel));

        String html = wrapLayout(
                "Lời mời cộng tác",
                "Tham gia " + safeProject,
                body,
                "Chấp nhận lời mời",
                inviteUrl,
                "Nếu bạn chưa có tài khoản Kancrew, bạn có thể đăng ký trực tiếp bằng email này và tự động vào dự án."
        );
        return new RenderedEmail(subject, html);
    }

    public RenderedEmail renderVerifyEmail(String displayName, String rawToken) {
        String safeName = escOrDefault(displayName, "bạn");
        String verifyUrl = baseFrontendUrl() + "/verify-email?token=" + urlEncode(rawToken);

        String subject = sanitizeHeader("[Kancrew] Xác thực địa chỉ email tài khoản");
        String body = """
                <p style="margin:0 0 12px;color:#2C1E16;font-size:15px;line-height:1.6;">
                  Xin chào <strong>%s</strong>, cảm ơn bạn đã đăng ký tài khoản Kancrew.
                </p>
                <p style="margin:0 0 16px;color:#6B5848;font-size:14px;line-height:1.6;">
                  Vui lòng xác thực địa chỉ email trong vòng <strong>24 giờ</strong> để bảo vệ tài khoản và nhận thông báo quan trọng từ dự án.
                </p>
                """.formatted(safeName);

        String html = wrapLayout(
                "Xác thực tài khoản",
                "Xác nhận email của bạn",
                body,
                "Xác thực email",
                verifyUrl,
                "Nếu bạn không thực hiện đăng ký tại Kancrew, bạn có thể bỏ qua email này."
        );
        return new RenderedEmail(subject, html);
    }

    public RenderedEmail renderResetPasswordEmail(String displayName, String rawToken) {
        String safeName = escOrDefault(displayName, "bạn");
        String resetUrl = baseFrontendUrl() + "/reset-password?token=" + urlEncode(rawToken);

        String subject = sanitizeHeader("[Kancrew] Đặt lại mật khẩu đăng nhập");
        String body = """
                <p style="margin:0 0 12px;color:#2C1E16;font-size:15px;line-height:1.6;">
                  Xin chào <strong>%s</strong>, chúng tôi đã nhận được yêu cầu đặt lại mật khẩu cho tài khoản Kancrew của bạn.
                </p>
                <p style="margin:0 0 16px;color:#6B5848;font-size:14px;line-height:1.6;">
                  Liên kết khôi phục chỉ dùng được <strong>1 lần</strong> và hết hạn sau <strong>30 phút</strong>. Sau khi đổi mật khẩu, toàn bộ phiên đăng nhập cũ sẽ được thu hồi.
                </p>
                """.formatted(safeName);

        String html = wrapLayout(
                "Bảo mật tài khoản",
                "Yêu cầu đặt lại mật khẩu",
                body,
                "Đặt lại mật khẩu",
                resetUrl,
                "Cảnh báo bảo mật: Nếu không phải bạn yêu cầu, hãy bỏ qua email này — mật khẩu hiện tại của bạn vẫn an toàn."
        );
        return new RenderedEmail(subject, html);
    }

    public RenderedEmail renderOverdueDigestEmail(
            String recipientName,
            String projectName,
            UUID projectId,
            List<OverdueTaskItem> overdueTasks
    ) {
        String safeRecipient = escOrDefault(recipientName, "bạn");
        String safeProject = escOrDefault(projectName, "Kancrew Project");
        List<OverdueTaskItem> safeItems = overdueTasks == null ? List.of() : overdueTasks;
        String boardUrl = baseFrontendUrl() + "/projects/" + projectId + "/board";

        StringBuilder rows = new StringBuilder();
        int limit = Math.min(safeItems.size(), MAX_LIST_ITEMS);
        for (int i = 0; i < limit; i++) {
            OverdueTaskItem item = safeItems.get(i);
            String key = escOrDefault(item.taskKey(), "TASK");
            String title = escOrDefault(item.title(), "(Không có tiêu đề)");
            String dueStr = item.dueDate() != null ? DATE_TIME_FMT.format(item.dueDate()) : "N/A";
            String assigneeStr = item.assigneeUsername() != null && !item.assigneeUsername().isBlank()
                    ? "@" + HtmlUtils.htmlEscape(item.assigneeUsername())
                    : "Chưa gán";
            rows.append("""
                    <tr>
                      <td style="padding:8px 10px;border-bottom:1px solid #E6DAC6;font-family:Consolas,monospace;font-size:12px;color:#B91C1C;white-space:nowrap;">%s</td>
                      <td style="padding:8px 10px;border-bottom:1px solid #E6DAC6;font-size:13px;color:#2C1E16;">%s</td>
                      <td style="padding:8px 10px;border-bottom:1px solid #E6DAC6;font-size:12px;color:#6B5848;white-space:nowrap;">%s</td>
                      <td style="padding:8px 10px;border-bottom:1px solid #E6DAC6;font-size:12px;color:#6B5848;white-space:nowrap;">%s</td>
                    </tr>
                    """.formatted(key, title, HtmlUtils.htmlEscape(dueStr), assigneeStr));
        }

        String extraNotice = safeItems.size() > limit
                ? "<p style=\"margin:10px 0 0;color:#6B5848;font-size:12px;\">... và " + (safeItems.size() - limit) + " công việc quá hạn khác trên bảng.</p>"
                : "";

        String subject = sanitizeHeader("[Kancrew] Cảnh báo " + safeItems.size() + " công việc quá hạn — " + plainOrDefault(projectName, "Kancrew Project"));
        String body = """
                <p style="margin:0 0 12px;color:#2C1E16;font-size:15px;line-height:1.6;">
                  Xin chào <strong>%s</strong>, dự án <strong>%s</strong> hiện có <strong>%d</strong> thẻ công việc đã quá hạn nhưng chưa hoàn tất:
                </p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border:1px solid #E6DAC6;border-radius:8px;border-collapse:collapse;background:#FFFDF8;margin-bottom:12px;">
                  <thead>
                    <tr style="background:#EFE6D5;">
                      <th align="left" style="padding:8px 10px;font-size:11px;color:#5D4037;text-transform:uppercase;">Mã</th>
                      <th align="left" style="padding:8px 10px;font-size:11px;color:#5D4037;text-transform:uppercase;">Công việc</th>
                      <th align="left" style="padding:8px 10px;font-size:11px;color:#5D4037;text-transform:uppercase;">Hạn chót</th>
                      <th align="left" style="padding:8px 10px;font-size:11px;color:#5D4037;text-transform:uppercase;">Phụ trách</th>
                    </tr>
                  </thead>
                  <tbody>
                    %s
                  </tbody>
                </table>
                %s
                """.formatted(safeRecipient, safeProject, safeItems.size(), rows.toString(), extraNotice);

        String html = wrapLayout(
                "Nhắc việc quá hạn",
                "Cảnh báo Overdue Tasks",
                body,
                "Mở bảng Kanban",
                boardUrl,
                "Bạn nhận được email này vì dự án đang bật thông báo Email."
        );
        return new RenderedEmail(subject, html);
    }

    public RenderedEmail renderWeeklyReportEmail(
            String recipientName,
            String projectName,
            UUID projectId,
            WeeklyReportResponse report
    ) {
        String safeRecipient = escOrDefault(recipientName, "bạn");
        String safeProject = escOrDefault(projectName, "Kancrew Project");
        String boardUrl = baseFrontendUrl() + "/projects/" + projectId + "/board";

        String periodLabel = (report != null && report.periodStart() != null && report.periodEnd() != null)
                ? HtmlUtils.htmlEscape(report.periodStart() + " -> " + report.periodEnd())
                : HtmlUtils.htmlEscape(DATE_FMT.format(Instant.now()));

        WeeklyReportDeterministicMetrics metrics = report != null ? report.deterministicMetrics() : null;
        int totalTasks = metrics != null ? metrics.totalTasks() : 0;
        int completed = metrics != null ? metrics.completedThisWeek() : 0;
        int onTime = metrics != null ? metrics.onTimeRate() : 0;
        int overdue = metrics != null ? metrics.overdueCount() : 0;
        int blocked = metrics != null ? metrics.blockedCount() : 0;
        double avgCycleDays = metrics != null ? metrics.avgCycleTimeDays() : 0.0;

        StringBuilder aiHtml = new StringBuilder();
        WeeklyReportAiSummary ai = report != null ? report.aiSummary() : null;
        if (ai != null) {
            aiHtml.append("<div style=\"margin-top:16px;padding:12px 14px;border-radius:8px;background:#FAF5EB;border:1px solid #CBB697;\">")
                    .append("<p style=\"margin:0 0 8px;font-size:13px;font-weight:700;color:#5D4037;\">Phân tích tổng quan (AI)</p>")
                    .append("<p style=\"margin:0 0 10px;font-size:13px;color:#2C1E16;line-height:1.55;\">")
                    .append(escOrDefault(ai.executiveSummary(), ""))
                    .append("</p>");
            appendBulletBlock(aiHtml, "Điểm nghẽn cần lưu ý", ai.bottlenecks());
            appendBulletBlock(aiHtml, "Ưu tiên tuần tới", ai.nextWeekFocus());
            aiHtml.append("</div>");
        } else {
            aiHtml.append("<p style=\"margin:12px 0 0;font-size:12px;color:#6B5848;font-style:italic;\">")
                    .append("Lưu ý: Tóm tắt AI tạm thời bỏ qua; các chỉ số SQL bên trên chính xác 100%.")
                    .append("</p>");
        }

        String subject = sanitizeHeader("[Kancrew] Báo cáo tuần " + plainOrDefault(projectName, "Kancrew Project"));
        String body = """
                <p style="margin:0 0 12px;color:#2C1E16;font-size:15px;line-height:1.6;">
                  Xin chào <strong>%s</strong>, báo cáo tổng hợp tuần (<strong>%s</strong>) của dự án <strong>%s</strong> đã sẵn sàng:
                </p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border-collapse:collapse;background:#FFFDF8;border:1px solid #E6DAC6;">
                  <tr>
                    <td style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:13px;color:#6B5848;">Hoàn thành trong tuần</td>
                    <td align="right" style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:14px;font-weight:700;color:#3F6212;">%d / %d task</td>
                  </tr>
                  <tr>
                    <td style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:13px;color:#6B5848;">Tỷ lệ đúng hạn</td>
                    <td align="right" style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:14px;font-weight:700;color:#2C1E16;">%d%%</td>
                  </tr>
                  <tr>
                    <td style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:13px;color:#6B5848;">Task quá hạn / Blocked</td>
                    <td align="right" style="padding:10px;border-bottom:1px solid #E6DAC6;font-size:14px;font-weight:700;color:#B91C1C;">%d quá hạn · %d blocked</td>
                  </tr>
                  <tr>
                    <td style="padding:10px;font-size:13px;color:#6B5848;">Cycle Time trung bình</td>
                    <td align="right" style="padding:10px;font-size:14px;font-weight:700;color:#5D4037;">%.1f ngày</td>
                  </tr>
                </table>
                %s
                """.formatted(safeRecipient, periodLabel, safeProject, completed, totalTasks, onTime, overdue, blocked, avgCycleDays, aiHtml.toString());

        String html = wrapLayout(
                "Báo cáo tiến độ tuần",
                "Weekly Report — " + safeProject,
                body,
                "Xem chi tiết trên Kancrew",
                boardUrl,
                "Báo cáo tuần tự động được tổng hợp từ dữ liệu thực tế của dự án."
        );
        return new RenderedEmail(subject, html);
    }

    private void appendBulletBlock(StringBuilder sb, String heading, List<String> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        sb.append("<p style=\"margin:8px 0 4px;font-size:12px;font-weight:700;color:#5D4037;\">")
                .append(HtmlUtils.htmlEscape(heading))
                .append("</p><ul style=\"margin:0 0 8px 18px;padding:0;color:#2C1E16;font-size:13px;line-height:1.5;\">");
        int count = Math.min(items.size(), 5);
        for (int i = 0; i < count; i++) {
            sb.append("<li>").append(escOrDefault(items.get(i), "")).append("</li>");
        }
        sb.append("</ul>");
    }

    private String wrapLayout(
            String eyebrow,
            String title,
            String bodyHtml,
            String ctaLabel,
            String ctaUrl,
            String footnote
    ) {
        String safeUrl = HtmlUtils.htmlEscape(sanitizeSafeHref(ctaUrl));
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:24px 12px;background-color:#EFE6D5;font-family:'Segoe UI',Inter,Arial,sans-serif;color:#2C1E16;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:600px;margin:0 auto;background-color:#FFFDF8;border:1px solid #CBB697;border-radius:12px;overflow:hidden;">
                    <tr>
                      <td style="background-color:#3E2723;padding:18px 24px;">
                        <div style="font-size:11px;letter-spacing:0.08em;text-transform:uppercase;color:#FEF3C7;font-weight:700;">KANCREW · %s</div>
                        <h1 style="margin:6px 0 0;font-size:20px;line-height:1.3;color:#FDF8F0;">%s</h1>
                      </td>
                    </tr>
                    <tr>
                      <td style="padding:24px;">
                        %s
                        <div style="margin-top:22px;text-align:center;">
                          <a href="%s" style="display:inline-block;padding:12px 24px;background-color:#D97706;color:#FFFFFF;text-decoration:none;font-size:14px;font-weight:700;border-radius:8px;">
                            %s
                          </a>
                        </div>
                      </td>
                    </tr>
                    <tr>
                      <td style="padding:14px 24px;background-color:#FAF5EB;border-top:1px solid #E6DAC6;font-size:12px;color:#6B5848;line-height:1.5;">
                        %s
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(
                title,
                HtmlUtils.htmlEscape(eyebrow),
                title,
                bodyHtml,
                safeUrl,
                HtmlUtils.htmlEscape(ctaLabel),
                HtmlUtils.htmlEscape(footnote)
        );
    }

    private String baseFrontendUrl() {
        String raw = emailProperties.getFrontendUrl();
        if (raw == null || raw.isBlank()) {
            return "http://localhost:5173";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return (trimmed.startsWith("https://") || trimmed.startsWith("http://"))
                ? trimmed
                : "http://localhost:5173";
    }

    static String sanitizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\r", " ").replace("\n", " ").replace("\0", "").trim();
    }

    private static String sanitizeSafeHref(String url) {
        if (url == null || url.isBlank()) {
            return "http://localhost:5173";
        }
        String trimmed = url.trim();
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            return trimmed;
        }
        return "http://localhost:5173";
    }

    private static String urlEncode(String val) {
        if (val == null) {
            return "";
        }
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private static String escOrDefault(String value, String fallback) {
        return HtmlUtils.htmlEscape(plainOrDefault(value, fallback));
    }

    private static String plainOrDefault(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
