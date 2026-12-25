package com.kancrew.notifications.webhook;

import com.kancrew.config.WebhookProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Component
public class WebhookSigningService {

    private static final String ENC_PREFIX = "enc:v1:";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final WebhookProperties webhookProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public WebhookSigningService(WebhookProperties webhookProperties) {
        this.webhookProperties = webhookProperties;
    }

    public String encryptSecretIfPresent(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            return null;
        }
        String trimmed = rawSecret.trim();
        byte[] iv = new byte[GCM_IV_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(trimmed.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return ENC_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt webhook signing secret", ex);
        }
    }

    public String resolveSigningSecret(ProjectWebhook webhook) {
        if (webhook != null && webhook.getSigningSecretEncrypted() != null && !webhook.getSigningSecretEncrypted().isBlank()) {
            String stored = webhook.getSigningSecretEncrypted().trim();
            if (stored.startsWith(ENC_PREFIX)) {
                return decryptSecret(stored.substring(ENC_PREFIX.length()));
            }
            return stored;
        }
        String configuredDefault = webhookProperties.getDefaultSigningSecret();
        return (configuredDefault != null && !configuredDefault.isBlank())
                ? configuredDefault
                : "dev-only-kancrew-webhook-signing-secret";
    }

    public String buildSignatureHeader(String secret, long epochSeconds, String rawPayload) {
        String signingBase = epochSeconds + "." + (rawPayload != null ? rawPayload : "");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(signingBase.getBytes(StandardCharsets.UTF_8));
            return "t=" + epochSeconds + ",v1=" + HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC webhook signature", ex);
        }
    }

    private String decryptSecret(String base64Combined) {
        try {
            byte[] combined = Base64.getDecoder().decode(base64Combined);
            if (combined.length <= GCM_IV_BYTES) {
                throw new IllegalStateException("Corrupted encrypted webhook secret");
            }
            byte[] iv = new byte[GCM_IV_BYTES];
            byte[] ciphertext = new byte[combined.length - GCM_IV_BYTES];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_BYTES);
            System.arraycopy(combined, GCM_IV_BYTES, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to decrypt webhook signing secret", ex);
        }
    }

    private SecretKeySpec deriveAesKey() {
        String keyMaterial = webhookProperties.getEncryptionSecret();
        if (keyMaterial == null || keyMaterial.isBlank()) {
            keyMaterial = webhookProperties.getDefaultSigningSecret();
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(keyMaterial.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(hash, "AES");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
