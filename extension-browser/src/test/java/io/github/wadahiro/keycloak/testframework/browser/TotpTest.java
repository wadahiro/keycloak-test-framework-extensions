package io.github.wadahiro.keycloak.testframework.browser;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class TotpTest {
    private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesTheRfc6238Vectors() {
        // RFC 6238 appendix B lists 8 digit codes; the 6 digit code is their last six digits.
        assertEquals("287082", Totp.code(RFC_KEY, Instant.ofEpochSecond(59)));
        assertEquals("081804", Totp.code(RFC_KEY, Instant.ofEpochSecond(1111111109L)));
        assertEquals("050471", Totp.code(RFC_KEY, Instant.ofEpochSecond(1111111111L)));
        assertEquals("005924", Totp.code(RFC_KEY, Instant.ofEpochSecond(1234567890L)));
    }

    @Test
    void decodesBase32WithSpacesAndLowerCase() {
        // "12345678901234567890" in Base32
        assertArrayEquals(RFC_KEY, Totp.decodeBase32("GEZD GNBV GY3T QOJQ GEZD GNBV GY3T QOJQ".toLowerCase()));
    }
}
