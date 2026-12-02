package com.example.studybudybackend.backend.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StudyBuddyJwtValidationTests {

    // Test-only values, not production configuration.
    private static final String ISSUER = "https://studybuddy.test";
    private static final String AUDIENCE = "studybuddy-api";

    private static RSAKey trustedKey;
    private static RSAKey otherKey;
    private static NimbusJwtDecoder decoder;

    @BeforeAll
    static void setUp() throws Exception {
        trustedKey = generateKey("trusted-test-key");
        otherKey = generateKey("untrusted-test-key");

        decoder = NimbusJwtDecoder
                .withPublicKey(trustedKey.toRSAPublicKey())
                .build();

        var issuerValidator =
                JwtValidators.createDefaultWithIssuer(ISSUER);

        var audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                audiences -> audiences != null
                        && audiences.contains(AUDIENCE)
        );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        issuerValidator,
                        audienceValidator
                )
        );
    }

    @Test
    void acceptsValidSignedToken() {
        String token = createToken(
                trustedKey,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );

        var jwt = decoder.decode(token);

        assertEquals("7", jwt.getSubject());
        assertEquals(ISSUER, jwt.getIssuer().toString());
        assertTrue(jwt.getAudience().contains(AUDIENCE));
    }

    @Test
    void rejectsExpiredToken() {
        String token = createToken(
                trustedKey,
                ISSUER,
                AUDIENCE,
                Instant.now().minusSeconds(600)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsUntrustedSignature() {
        String token = createToken(
                otherKey,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsIncorrectIssuer() {
        String token = createToken(
                trustedKey,
                "https://untrusted.test",
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsIncorrectAudience() {
        String token = createToken(
                trustedKey,
                ISSUER,
                "another-api",
                Instant.now().plusSeconds(300)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsMalformedToken() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode("not-a-valid-jwt")
        );
    }

    private static String createToken(
            RSAKey signingKey,
            String issuer,
            String audience,
            Instant expiresAt
    ) {
        var encoder = new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(signingKey))
        );

        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("7")
                .audience(List.of(audience))
                .issuedAt(expiresAt.minusSeconds(900))
                .expiresAt(expiresAt)
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(claims)
        ).getTokenValue();
    }

    private static RSAKey generateKey(String keyId) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);

        var pair = generator.generateKeyPair();

        return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate())
                .keyID(keyId)
                .build();
    }
}