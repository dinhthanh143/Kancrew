package com.kancrew.board;

import org.springframework.stereotype.Component;

@Component
public class FormulaInjectionSanitizer {

    public record SanitizedValue(String value, boolean neutralized) {
    }

    public SanitizedValue sanitize(String raw) {
        if (raw == null) {
            return new SanitizedValue(null, false);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return new SanitizedValue("", false);
        }

        int idx = 0;
        boolean modified = false;
        while (idx < trimmed.length()) {
            char ch = trimmed.charAt(idx);
            if (isFormulaTrigger(ch) || (modified && Character.isWhitespace(ch))) {
                modified = true;
                idx++;
            } else {
                break;
            }
        }

        if (!modified) {
            return new SanitizedValue(trimmed, false);
        }
        String cleaned = trimmed.substring(idx).trim();
        return new SanitizedValue(cleaned, true);
    }

    public boolean startsWithFormulaTrigger(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String trimmed = raw.trim();
        return isFormulaTrigger(trimmed.charAt(0));
    }

    private static boolean isFormulaTrigger(char ch) {
        return ch == '=' || ch == '+' || ch == '-' || ch == '@' || ch == '\t' || ch == '\r' || ch == '\n';
    }
}
