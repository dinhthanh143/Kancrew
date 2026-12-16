package com.kancrew.auth.validation;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class AuthValidationRules {

    public static final String USERNAME_REGEX = "^[a-z0-9._-]{3,30}$";
    public static final Pattern USERNAME_PATTERN = Pattern.compile(USERNAME_REGEX);
    public static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    public static final int PASSWORD_MIN_LENGTH = 8;
    public static final int PASSWORD_MAX_LENGTH = 100;

    public static final Set<String> RESERVED_KEYWORDS = Set.of(
            "admin", "root", "system", "support"
    );

    public static final Set<String> RESERVED_EXACT_NAMES = Set.of(
            "administrator", "kancrew", "moderator", "mod", "staff",
            "help", "security", "noreply", "postmaster"
    );

    private AuthValidationRules() {
    }

    public static String normalizeUsername(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("@")) {
            trimmed = trimmed.substring(1).trim();
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    public static String normalizeEmail(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidUsernameFormat(String normalizedUsername) {
        return normalizedUsername != null && USERNAME_PATTERN.matcher(normalizedUsername).matches();
    }

    public static boolean isReservedUsername(String normalizedUsername) {
        if (normalizedUsername == null || normalizedUsername.isBlank()) {
            return false;
        }
        if (RESERVED_EXACT_NAMES.contains(normalizedUsername)) {
            return true;
        }
        return RESERVED_KEYWORDS.stream().anyMatch(normalizedUsername::contains);
    }

    public static boolean isValidEmail(String normalizedEmail) {
        return normalizedEmail != null
                && !normalizedEmail.isBlank()
                && normalizedEmail.length() <= 255
                && EMAIL_PATTERN.matcher(normalizedEmail).matches();
    }

    public static boolean isStrongPassword(String password) {
        if (password == null || password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            return false;
        }
        boolean hasLower = false;
        boolean hasUpper = false;
        boolean hasDigit = false;
        for (int i = 0; i < password.length(); i++) {
            char ch = password.charAt(i);
            if (ch >= 'a' && ch <= 'z') hasLower = true;
            else if (ch >= 'A' && ch <= 'Z') hasUpper = true;
            else if (ch >= '0' && ch <= '9') hasDigit = true;
        }
        return hasLower && hasUpper && hasDigit;
    }
}
