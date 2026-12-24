package com.kancrew.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayMigrationValidationTest {

    private static final Pattern VERSIONED_FILE = Pattern.compile("^V(\\d+)__.+\\.sql$");

    @Test
    void migrationFilesHaveSequentialUniqueVersionsV1ThroughV5() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:db/migration/V*.sql");

        assertThat(resources).hasSizeGreaterThanOrEqualTo(5);

        List<Integer> versions = Arrays.stream(resources)
                .map(Resource::getFilename)
                .peek(name -> assertThat(name).matches(VERSIONED_FILE))
                .map(name -> {
                    Matcher m = VERSIONED_FILE.matcher(name);
                    assertThat(m.matches()).isTrue();
                    return Integer.parseInt(m.group(1));
                })
                .sorted()
                .toList();

        assertThat(versions).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void v5MigrationExtendsAiUsageLogsForBoardCopilot() throws IOException {
        String sql = readMigration("classpath:db/migration/V5__ai_usage_copilot_support.sql");
        assertThat(sql.toLowerCase())
                .contains("alter table ai_usage_logs")
                .contains("board_copilot")
                .contains("idx_ai_usage_logs_user_created");
        assertBalancedParentheses(sql);
    }

    @Test
    void v4MigrationDefinesRequiredAuthHardeningAndWebhookTables() throws IOException {
        String sql = readMigration("classpath:db/migration/V4__auth_tokens_and_hardening.sql");
        String normalized = sql.toLowerCase();

        assertThat(normalized)
                .contains("create table refresh_tokens")
                .contains("family_id")
                .contains("token_hash")
                .contains("replaced_by_token_id")
                .contains("revoked_at")
                .contains("create table password_reset_tokens")
                .contains("used_at")
                .contains("create table email_verification_tokens")
                .contains("verified_at")
                .contains("create table oauth_accounts")
                .contains("provider_user_id")
                .contains("create table webhook_delivery_logs")
                .contains("blocked_ssrf")
                .contains("alter table users")
                .contains("email_verified")
                .contains("onboarding_completed");

        assertBalancedParentheses(sql);
    }

    @Test
    void applicationYmlEnforcesValidateDdlAutoAndFlywayEnabled() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource appYml = resolver.getResource("classpath:application.yml");
        String yaml = new String(appYml.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(yaml).contains("ddl-auto: validate");
        assertThat(yaml).doesNotContain("ddl-auto: update");
        assertThat(yaml).contains("flyway:");
        assertThat(yaml).contains("enabled: true");
    }

    private String readMigration(String location) throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource resource = resolver.getResource(location);
        assertThat(resource.exists()).isTrue();
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void assertBalancedParentheses(String sql) {
        String withoutLineComments = sql.replaceAll("--[^\\r\\n]*", "");
        String stripped = withoutLineComments.replaceAll("/\\*[\\s\\S]*?\\*/", "");
        int depth = 0;
        boolean inSingleQuote = false;
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if (c == '\'' && (i == 0 || stripped.charAt(i - 1) != '\\')) {
                inSingleQuote = !inSingleQuote;
            } else if (!inSingleQuote) {
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                    assertThat(depth).isGreaterThanOrEqualTo(0);
                }
            }
        }
        assertThat(inSingleQuote).isFalse();
        assertThat(depth).isZero();
    }
}
