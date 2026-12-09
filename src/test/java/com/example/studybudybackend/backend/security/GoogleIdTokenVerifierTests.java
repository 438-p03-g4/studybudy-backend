package com.example.studybudybackend.backend.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class GoogleIdTokenVerifierTests {

    private static final String CLIENT_ID =
            "test-client.apps.googleusercontent.com";

    private NimbusJwtEncoder encoder;
    private GoogleIdTokenVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        KeyPair pair = generateKeyPair();

        encoder = encoderFor(pair);

        var decoder = NimbusJwtDecoder.withPublicKey(
                (RSAPublicKey) pair.getPublic()
        ).build();

        verifier = new GoogleIdTokenVerifier(CLIENT_ID, decoder);
    }

    @Test
    void acceptsValidGoogleIdentity() {
        var identity = verifier.verify(token(claims -> {}));

        assertAll(
                () -> assertEquals(
                        "google-user-123",
                        identity.providerSubject()
                ),
                () -> assertEquals(
                        "student@gmail.com",
                        identity.email()
                ),
                () -> assertEquals(
                        "Test Student",
                        identity.displayName()
                )
        );
    }

    @Test
    void acceptsGoogleIssuerWithoutHttpsPrefix() {
        var identity = verifier.verify(token(
                claims -> claims.issuer("accounts.google.com")
        ));

        assertEquals("google-user-123", identity.providerSubject());
    }

    @Test
    void rejectsWrongIssuer() {
        assertRejected(claims ->
                claims.issuer("https://untrusted.example")
        );
    }

    @Test
    void rejectsWrongAudience() {
        assertRejected(claims ->
                claims.audience(List.of("another-client"))
        );
    }

    @Test
    void rejectsExpiredToken() {
        assertRejected(claims -> {
            claims.issuedAt(Instant.now().minusSeconds(600));
            claims.expiresAt(Instant.now().minusSeconds(300));
        });
    }

    @Test
    void rejectsMissingExpiration() {
        assertRejected(claims ->
                claims.claims(values -> values.remove("exp"))
        );
    }

    @Test
    void rejectsUnverifiedEmail() {
        assertRejected(claims ->
                claims.claim("email_verified", false)
        );
    }

    @Test
    void rejectsMissingEmail() {
        assertRejected(claims ->
                claims.claims(values -> values.remove("email"))
        );
    }

    @Test
    void rejectsMissingSubject() {
        assertRejected(claims ->
                claims.claims(values -> values.remove("sub"))
        );
    }

    @Test
    void rejectsWrongAuthorizedParty() {
        assertRejected(claims ->
                claims.claim("azp", "another-client")
        );
    }

    @Test
    void rejectsMultipleAudiencesWithoutAuthorizedParty() {
        assertRejected(claims ->
                claims.audience(List.of(CLIENT_ID, "another-client"))
        );
    }

    @Test
    void acceptsMultipleAudiencesWithCorrectAuthorizedParty() {
        var identity = verifier.verify(token(claims -> {
            claims.audience(List.of(CLIENT_ID, "another-client"));
            claims.claim("azp", CLIENT_ID);
        }));

        assertEquals("google-user-123", identity.providerSubject());
    }

    @Test
    void rejectsInvalidSignature() throws Exception {
        var untrustedEncoder = encoderFor(generateKeyPair());

        String signedToken = encode(
                untrustedEncoder,
                defaultClaims()
        );

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> verifier.verify(signedToken)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    private void assertRejected(
            Consumer<JwtClaimsSet.Builder> customize
    ) {
        String signedToken = token(customize);

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> verifier.verify(signedToken)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    private String token(
            Consumer<JwtClaimsSet.Builder> customize
    ) {
        var claims = defaultClaims();
        customize.accept(claims);

        return encode(encoder, claims);
    }

    private JwtClaimsSet.Builder defaultClaims() {
        var now = Instant.now();

        return JwtClaimsSet.builder()
                .issuer("https://accounts.google.com")
                .subject("google-user-123")
                .audience(List.of(CLIENT_ID))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("email", "student@gmail.com")
                .claim("email_verified", true)
                .claim("name", "Test Student");
    }

    private String encode(
            NimbusJwtEncoder signingEncoder,
            JwtClaimsSet.Builder claims
    ) {
        var header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .build();

        return signingEncoder.encode(
                JwtEncoderParameters.from(header, claims.build())
        ).getTokenValue();
    }

    private KeyPair generateKeyPair() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private NimbusJwtEncoder encoderFor(KeyPair pair) {
        var key = new RSAKey.Builder(
                (RSAPublicKey) pair.getPublic()
        )
                .privateKey((RSAPrivateKey) pair.getPrivate())
                .build();

        return new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(key))
        );
    }
}