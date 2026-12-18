package com.pashe.app.healthpassport;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class HealthPassportTokenService {
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();

    private final SecretKeySpec encryptionKey;

    public HealthPassportTokenService(
            @Value("${PASHE_HEALTH_PASSPORT_TOKEN_KEY:${pashe.auth.jwt-secret}}") String secret) {
        byte[] master = Base64.getDecoder().decode(secret);
        if (master.length < 32) throw new IllegalArgumentException("Passport token key must contain at least 32 bytes");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(master, "HmacSHA256"));
            encryptionKey = new SecretKeySpec(mac.doFinal(
                    "pashe/health-passport/token-encryption/v1".getBytes(StandardCharsets.US_ASCII)), "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Passport encryption unavailable", ex);
        }
    }

    public String encrypt(UUID userId, String token) {
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(userId.toString().getBytes(StandardCharsets.US_ASCII));
            byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII));
            byte[] combined = Arrays.copyOf(nonce, nonce.length + ciphertext.length);
            System.arraycopy(ciphertext, 0, combined, nonce.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Cannot encrypt passport token", ex);
        }
    }

    /** Legacy hashes, damaged ciphertext, and key rotation need explicit re-issuance. */
    public String recover(UUID userId, String encrypted) {
        if (encrypted == null) return null;
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted);
            if (combined.length != 12 + 43 + 16) return null;
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey,
                    new GCMParameterSpec(128, Arrays.copyOf(combined, 12)));
            cipher.updateAAD(userId.toString().getBytes(StandardCharsets.US_ASCII));
            String token = new String(cipher.doFinal(combined, 12, combined.length - 12), StandardCharsets.US_ASCII);
            return isValidFormat(token) ? token : null;
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return null;
        }
    }

    public String generate() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public boolean isValidFormat(String token) {
        return token != null && FORMAT.matcher(token).matches();
    }

    public String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
