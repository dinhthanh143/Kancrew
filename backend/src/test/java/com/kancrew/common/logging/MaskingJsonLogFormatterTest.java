package com.kancrew.common.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.common.TraceIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MaskingJsonLogFormatterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void masksJwtsBearerHeadersCookiesPasswordsApiKeysAndDbPasswords() {
        String sample = "Auth Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1MSJ9.sig123456789 "
                + "cookie kancrew_refresh_token=raw-refresh-999 "
                + "url https://app.kancrew.vn/reset-password?token=resetTok123 "
                + "invite https://app.kancrew.vn/invite/invTokAbcdef123456 "
                + "json {\"password\":\"P@ssw0rd123\",\"signingSecret\":\"whsec_999\"} "
                + "db postgresql://kancrew:topsecretpass@localhost:5432/kancrew "
                + "task KC-01";

        String masked = LogMaskingUtil.mask(sample);

        assertThat(masked)
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9")
                .doesNotContain("raw-refresh-999")
                .doesNotContain("resetTok123")
                .doesNotContain("invTokAbcdef123456")
                .doesNotContain("P@ssw0rd123")
                .doesNotContain("whsec_999")
                .doesNotContain("topsecretpass")
                .contains("[MASKED_JWT]")
                .contains("task KC-01");

        assertThat(LogMaskingUtil.maskMdcEntry("Authorization", "Bearer abcdefgh1234")).isEqualTo("***");
        assertThat(LogMaskingUtil.maskMdcEntry("traceId", "trace-xyz-123")).isEqualTo("trace-xyz-123");
    }

    @Test
    void formatsStructuredSingleLineJsonAndMasksExceptionMessages() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger("com.kancrew.test.Logger");
        RuntimeException err = new RuntimeException("Upstream failed with apiKey=AIzaSecretValue99");
        LoggingEvent event = new LoggingEvent(
                Logger.FQCN,
                root,
                Level.ERROR,
                "Request failed for task {} with token=secretTokenAbc",
                err,
                new Object[] { "KC-04" }
        );
        event.setMDCPropertyMap(Map.of(TraceIdFilter.TRACE_ID_KEY, "trace-9988"));

        MaskingJsonLogFormatter formatter = new MaskingJsonLogFormatter();
        String line = formatter.format(event);

        assertThat(line).endsWith(System.lineSeparator());
        Map<String, Object> parsed = objectMapper.readValue(line, new TypeReference<>() {});
        assertThat(parsed.get("level")).isEqualTo("ERROR");
        assertThat(parsed.get("service")).isEqualTo("kancrew-backend");
        assertThat(parsed.get("traceId")).isEqualTo("trace-9988");
        assertThat(String.valueOf(parsed.get("message")))
                .contains("KC-04")
                .doesNotContain("secretTokenAbc");
        assertThat(String.valueOf(parsed.get("exception")))
                .contains("RuntimeException")
                .doesNotContain("AIzaSecretValue99");
    }
}
