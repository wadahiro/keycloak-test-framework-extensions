package io.github.wadahiro.keycloak.testframework.browser;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Time-based one-time passwords (RFC 6238: HMAC-SHA1, 30 second step, 6 digits), which is what Keycloak's default OTP
 * policy uses. Enough to answer an OTP prompt in a test without an authenticator app.
 */
public final class Totp {
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int STEP_SECONDS = 30;

    private Totp() {}

    /**
     * The code for a secret as Keycloak shows it when the user cannot scan the QR code: Base32, usually in groups
     * separated by spaces.
     */
    public static String codeFromBase32(String base32Secret) {
        return code(decodeBase32(base32Secret), Instant.now());
    }

    /**
     * The code for a secret given as plain text. {@code UserBuilder.totpSecret(String)} stores its argument as it is,
     * and Keycloak uses the characters of that string as the key.
     */
    public static String codeFromText(String secret) {
        return code(secret.getBytes(StandardCharsets.UTF_8), Instant.now());
    }

    /** The code for {@code key} at {@code at}. */
    public static String code(byte[] key, Instant at) {
        long counter = at.getEpochSecond() / STEP_SECONDS;
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            return String.format("%06d", binary % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 is not available", e);
        }
    }

    /** Seconds left before the current code stops being valid. */
    public static long secondsRemaining() {
        return STEP_SECONDS - (Instant.now().getEpochSecond() % STEP_SECONDS);
    }

    static byte[] decodeBase32(String text) {
        String clean = text.replaceAll("[\\s=-]", "").toUpperCase(java.util.Locale.ROOT);
        ByteBuffer out = ByteBuffer.allocate(clean.length() * 5 / 8);
        int buffer = 0;
        int bits = 0;
        for (char c : clean.toCharArray()) {
            int value = BASE32.indexOf(c);
            if (value < 0) throw new IllegalArgumentException("Not a Base32 secret: " + text);
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                out.put((byte) (buffer >> (bits - 8)));
                bits -= 8;
            }
        }
        return out.array();
    }
}
