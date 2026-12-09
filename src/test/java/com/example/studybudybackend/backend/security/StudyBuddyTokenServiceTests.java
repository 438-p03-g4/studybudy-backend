package com.example.studybudybackend.backend.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StudyBuddyTokenServiceTests {

    private static final String ISSUER = "https://studybuddy.test";
    private static final String AUDIENCE = "studybuddy-api";

    @TempDir
    Path temporaryDirectory;

    private StudyBuddyTokenService service;
    private JwtDecoder decoder;
    private Instant issuedAt;

    @BeforeEach
    void setUp() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var keyPair = generator.generateKeyPair();

        var publicKey = (RSAPublicKey) keyPair.getPublic();
        var privateKey = (RSAPrivateKey) keyPair.getPrivate();

        var signingKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .build();

        var encoder = new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(signingKey))
        );

        issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        service = new StudyBuddyTokenService(
                encoder,
                ISSUER,
                AUDIENCE,
                Duration.ofMinutes(15),
                Clock.fixed(issuedAt, java.time.ZoneOffset.UTC)
        );

        var encodedPublicKey = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(publicKey.getEncoded());

        var publicKeyFile = temporaryDirectory.resolve("public.pem");

        Files.writeString(
                publicKeyFile,
                "-----BEGIN PUBLIC KEY-----\n"
                        + encodedPublicKey
                        + "\n-----END PUBLIC KEY-----\n"
        );

        decoder = new ProductionJwtDecoderConfig()
                .productionGroupJwtDecoder(
                        new FileSystemResource(publicKeyFile),
                        ISSUER,
                        AUDIENCE
                );
    }

    @Test
    void issuedTokenIsAcceptedByProductionDecoder() {
        var result = service.issueForUser(7L);

        var jwt = decoder.decode(result.accessToken());

        assertAll(
                () -> assertEquals("Bearer", result.tokenType()),
                () -> assertEquals(900L, result.expiresIn()),
                () -> assertEquals("7", jwt.getSubject()),
                () -> assertEquals(ISSUER, jwt.getClaimAsString("iss")),
                () -> assertEquals(List.of(AUDIENCE), jwt.getAudience()),
                () -> assertEquals(issuedAt, jwt.getIssuedAt()),
                () -> assertEquals(
                        issuedAt.plusSeconds(900),
                        jwt.getExpiresAt()
                ),
                () -> assertEquals("RS256", jwt.getHeaders().get("alg")),
                () -> assertNotNull(jwt.getId())
        );
    }

    @Test
    void eachTokenHasItsOwnIdentifier() {
        var first = decoder.decode(
                service.issueForUser(7L).accessToken()
        );
        var second = decoder.decode(
                service.issueForUser(7L).accessToken()
        );

        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void rejectsInvalidUserIds() {
        assertAll(
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> service.issueForUser(0L)
                ),
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> service.issueForUser(-1L)
                )
        );
    }
}
