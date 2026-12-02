package com.example.studybudybackend.backend.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;

public final class JwtTestTokens {

    // Test-only values; these do not configure production.
    public static final String ISSUER = "https://studybuddy.test";
    public static final String AUDIENCE = "studybuddy-api";

    private static final RSAKey TRUSTED_KEY = generateKey("trusted-test-key");
    private static final RSAKey UNTRUSTED_KEY = generateKey("untrusted-test-key");

    private JwtTestTokens() {
    }

    public static RSAPublicKey publicKey() {
        try {
            return TRUSTED_KEY.toRSAPublicKey();
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Cannot read the test public key",
                    exception
            );
        }
    }

    public static String validToken(Long userId) {
        return createToken(
                TRUSTED_KEY,
                userId,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );
    }

    public static String expiredToken(Long userId) {
        return createToken(
                TRUSTED_KEY,
                userId,
                ISSUER,
                AUDIENCE,
                Instant.now().minusSeconds(600)
        );
    }

    public static String invalidSignatureToken(Long userId) {
        return createToken(
                UNTRUSTED_KEY,
                userId,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );
    }

    public static String wrongIssuerToken(Long userId) {
        return createToken(
                TRUSTED_KEY,
                userId,
                "https://untrusted.test",
                AUDIENCE,
                Instant.now().plusSeconds(300)
        );
    }

    public static String wrongAudienceToken(Long userId) {
        return createToken(
                TRUSTED_KEY,
                userId,
                ISSUER,
                "another-api",
                Instant.now().plusSeconds(300)
        );
    }

    private static String createToken(
            RSAKey signingKey,
            Long userId,
            String issuer,
            String audience,
            Instant expiresAt
    ) {
        var encoder = new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(signingKey))
        );

        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .audience(List.of(audience))
                .issuedAt(expiresAt.minusSeconds(900))
                .expiresAt(expiresAt)
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(claims)
        ).getTokenValue();
    }

    private static RSAKey generateKey(String keyId) {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);

            var pair = generator.generateKeyPair();

            return new RSAKey.Builder(
                    (RSAPublicKey) pair.getPublic()
            )
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(keyId)
                    .build();
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Cannot generate the test signing key",
                    exception
            );
        }
    }
}