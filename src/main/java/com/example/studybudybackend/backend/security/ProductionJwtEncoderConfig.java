package com.example.studybudybackend.backend.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.Assert;

import java.io.IOException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class ProductionJwtEncoderConfig {

    @Bean
    JwtEncoder studyBuddyJwtEncoder(
            @Value("${app.security.token-issuance.private-key-location}")
            Resource privateKeyResource,

            @Value("${app.security.group-jwt.public-key-location}")
            Resource publicKeyResource
    ) throws IOException {

        RSAPrivateKey privateKey;
        RSAPublicKey publicKey;

        try (var input = privateKeyResource.getInputStream()) {
            privateKey = RsaKeyConverters.pkcs8().convert(input);
        }

        try (var input = publicKeyResource.getInputStream()) {
            publicKey = RsaKeyConverters.x509().convert(input);
        }

        Assert.notNull(privateKey, "A valid RSA private key is required");
        Assert.notNull(publicKey, "A valid RSA public key is required");

        Assert.isTrue(
                publicKey.getModulus().bitLength() >= 2048,
                "The RSA key must contain at least 2048 bits"
        );

        Assert.isTrue(
                privateKey.getModulus().equals(publicKey.getModulus()),
                "The RSA private and public keys must belong together"
        );

        var signingKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .build();

        return new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(signingKey))
        );
    }

    @Bean
    StudyBuddyTokenService studyBuddyTokenService(
            JwtEncoder encoder,

            @Value("${app.security.group-jwt.issuer}")
            String issuer,

            @Value("${app.security.group-jwt.audience}")
            String audience,

            @Value("${app.security.token-issuance.lifetime:PT15M}")
            Duration lifetime
    ) {
        return new StudyBuddyTokenService(
                encoder,
                issuer,
                audience,
                lifetime,
                Clock.systemUTC()
        );
    }
}
