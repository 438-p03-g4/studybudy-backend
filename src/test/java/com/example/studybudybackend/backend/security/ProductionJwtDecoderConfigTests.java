package com.example.studybudybackend.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ProductionJwtDecoderConfigTests {

    @TempDir
    Path temporaryDirectory;

    private FileSystemResource publicKeyResource;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() throws IOException {
        String encodedKey = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(JwtTestTokens.publicKey().getEncoded());

        String pem = """
                -----BEGIN PUBLIC KEY-----
                %s
                -----END PUBLIC KEY-----
                """.formatted(encodedKey);

        Path keyFile = temporaryDirectory.resolve("test-public-key.pem");

        Files.writeString(
                keyFile,
                pem,
                StandardCharsets.US_ASCII
        );

        publicKeyResource = new FileSystemResource(keyFile);

        decoder = new ProductionJwtDecoderConfig()
                .productionGroupJwtDecoder(
                        publicKeyResource,
                        JwtTestTokens.ISSUER,
                        JwtTestTokens.AUDIENCE
                );
    }

    @Test
    void acceptsValidTokenUsingPublicKeyFromFile() {
        var jwt = decoder.decode(
                JwtTestTokens.validToken(7L)
        );

        assertEquals("7", jwt.getSubject());
        assertEquals(
                JwtTestTokens.ISSUER,
                jwt.getIssuer().toString()
        );
        assertTrue(
                jwt.getAudience().contains(JwtTestTokens.AUDIENCE)
        );
    }

    @Test
    void rejectsExpiredToken() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        JwtTestTokens.expiredToken(7L)
                )
        );
    }

    @Test
    void rejectsInvalidSignature() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        JwtTestTokens.invalidSignatureToken(7L)
                )
        );
    }

    @Test
    void rejectsWrongIssuer() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        JwtTestTokens.wrongIssuerToken(7L)
                )
        );
    }

    @Test
    void rejectsWrongAudience() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        JwtTestTokens.wrongAudienceToken(7L)
                )
        );
    }

    @Test
    void rejectsMalformedToken() {
        assertThrows(
                JwtException.class,
                () -> decoder.decode("not-a-valid-jwt")
        );
    }

    @Test
    void rejectsMissingPublicKeyFile() {
        var missingResource = new FileSystemResource(
                temporaryDirectory.resolve("missing.pem")
        );

        assertThrows(
                IOException.class,
                () -> new ProductionJwtDecoderConfig()
                        .productionGroupJwtDecoder(
                                missingResource,
                                JwtTestTokens.ISSUER,
                                JwtTestTokens.AUDIENCE
                        )
        );
    }

    @Test
    void rejectsBlankIssuer() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ProductionJwtDecoderConfig()
                        .productionGroupJwtDecoder(
                                publicKeyResource,
                                " ",
                                JwtTestTokens.AUDIENCE
                        )
        );
    }

    @Test
    void rejectsBlankAudience() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ProductionJwtDecoderConfig()
                        .productionGroupJwtDecoder(
                                publicKeyResource,
                                JwtTestTokens.ISSUER,
                                " "
                        )
        );
    }
}
