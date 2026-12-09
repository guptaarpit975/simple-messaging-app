package com.example.messaging.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTests {

    private static final String SECRET = "a-test-secret-with-more-than-thirty-two-characters-123";

    @Test
    void generatedTokenContainsTheUsernameAsSubject() {
        JwtService jwtService = new JwtService(SECRET, 60_000);

        String token = jwtService.generateToken("alice");

        assertThat(jwtService.extractUsername(token)).isEqualTo("alice");
    }

    @Test
    void validTokenIsAcceptedForItsOwner() {
        JwtService jwtService = new JwtService(SECRET, 60_000);
        String token = jwtService.generateToken("alice");

        assertThat(jwtService.isValid(token, "alice")).isTrue();
    }

    @Test
    void validTokenIsRejectedForAnotherUsername() {
        JwtService jwtService = new JwtService(SECRET, 60_000);
        String token = jwtService.generateToken("alice");

        assertThat(jwtService.isValid(token, "bob")).isFalse();
    }

    @Test
    void tokenWithATamperedSignatureIsRejected() {
        JwtService jwtService = new JwtService(SECRET, 60_000);
        String token = jwtService.generateToken("alice");

        assertThat(jwtService.isValid(token + "tampered", "alice")).isFalse();
    }

    @Test
    void alreadyExpiredTokenIsRejected() {
        JwtService jwtService = new JwtService(SECRET, -1_000);
        String token = jwtService.generateToken("alice");

        assertThat(jwtService.isValid(token, "alice")).isFalse();
    }

    @Test
    void secretShorterThanThirtyTwoCharactersIsRejected() {
        assertThatThrownBy(() -> new JwtService("too-short", 60_000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("app.jwt.secret must contain at least 32 characters");
    }
}
