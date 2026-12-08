package com.example.studybudybackend.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProductionJwtEncoderConfigTests {

    private static final String ISSUER = "https://studybuddy.test";
    private static final String AUDIENCE = "studybuddy-api";

    @TempDir
    Path temporaryDirectory;

    private final ProductionJwtEncoderConfig config =
            new ProductionJwtEncoderConfig();

    private Resource privateKeyResource;
    private Resource publicKeyResource;

    @BeforeEach
    void setUp() throws Exception {
        var keyPair = generateKeyPair();

        privateKeyResource = writeKey(
                "private.pem",
                "PRIVATE KEY",
                keyPair.getPrivate()
        );

        publicKeyResource = writeKey(
                "public.pem",
                "PUBLIC KEY",
                keyPair.getPublic()
        );
    }

    @Test
    void configuredEncoderProducesAcceptedTokens() throws Exception {
        var encoder = config.studyBuddyJwtEncoder(
                privateKeyResource,
                publicKeyResource
        );

        var service = config.studyBuddyTokenService(
                encoder,
                ISSUER,
                AUDIENCE,
                Duration.ofMinutes(15)
        );

        var decoder = new ProductionJwtDecoderConfig()
                .productionGroupJwtDecoder(
                        publicKeyResource,
                        ISSUER,
                        AUDIENCE
                );

        var issued = service.issueForUser(7L);
        var decoded = decoder.decode(issued.accessToken());

        assertAll(
                () -> assertEquals("7", decoded.getSubject()),
                () -> assertEquals(
                        ISSUER,
                        decoded.getClaimAsString("iss")
                ),
                () -> assertEquals(
                        List.of(AUDIENCE),
                        decoded.getAudience()
                ),
                () -> assertEquals(
                        Duration.ofMinutes(15),
                        Duration.between(
                                decoded.getIssuedAt(),
                                decoded.getExpiresAt()
                        )
                )
        );
    }

    @Test
    void rejectsKeysThatDoNotBelongTogether() throws Exception {
        var otherKeyPair = generateKeyPair();

        var otherPublicKey = writeKey(
                "other-public.pem",
                "PUBLIC KEY",
                otherKeyPair.getPublic()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> config.studyBuddyJwtEncoder(
                        privateKeyResource,
                        otherPublicKey
                )
        );
    }

    @Test
    void rejectsMissingPrivateKey() {
        var missingKey = new FileSystemResource(
                temporaryDirectory.resolve("missing.pem")
        );

        assertThrows(
                IOException.class,
                () -> config.studyBuddyJwtEncoder(
                        missingKey,
                        publicKeyResource
                )
        );
    }

    private KeyPair generateKeyPair() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private Resource writeKey(
            String filename,
            String label,
            Key key
    ) throws IOException {
        var encoded = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(key.getEncoded());

        var file = temporaryDirectory.resolve(filename);

        Files.writeString(
                file,
                "-----BEGIN " + label + "-----\n"
                        + encoded
                        + "\n-----END " + label + "-----\n"
        );

        return new FileSystemResource(file);
    }
}
