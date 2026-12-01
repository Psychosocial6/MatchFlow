package ru.matchflow.services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmailVerificationTokenServiceTest {
    private final EmailVerificationTokenService tokens = new EmailVerificationTokenService();

    @Test
    void generatesDifferentUrlSafeTokens() {
        String first = tokens.generateToken();
        String second = tokens.generateToken();
        assertTrue(first.matches("[A-Za-z0-9_-]{43}"));
        assertTrue(second.matches("[A-Za-z0-9_-]{43}"));
        assertNotEquals(first, second);
    }

    @Test
    void hashesAsLowercaseSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                tokens.hashToken("abc"));
    }
}
