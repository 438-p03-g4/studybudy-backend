package com.example.studybudybackend.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.Assert;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "app.security.group-jwt",
        name = "enabled",
        havingValue = "true"
)
public class ProductionJwtDecoderConfig {

    @Bean
    JwtDecoder productionGroupJwtDecoder(
            @Value("${app.security.group-jwt.public-key-location}")
            Resource publicKeyResource,

            @Value("${app.security.group-jwt.issuer}")
            String issuer,

            @Value("${app.security.group-jwt.audience}")
            String audience
    ) throws IOException {

        Assert.hasText(issuer, "JWT issuer must not be blank");
        Assert.hasText(audience, "JWT audience must not be blank");

        RSAPublicKey publicKey;

        try (var input = publicKeyResource.getInputStream()) {
            publicKey = RsaKeyConverters.x509().convert(input);
        }

        Assert.notNull(publicKey, "A valid RSA public key is required");
        Assert.isTrue(
                publicKey.getModulus().bitLength() >= 2048,
                "The RSA public key must contain at least 2048 bits"
        );

        var decoder = NimbusJwtDecoder
                .withPublicKey(publicKey)
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();

        var issuerAndTimeValidator =
                JwtValidators.createDefaultWithIssuer(issuer);

        var audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                audiences -> audiences != null
                        && audiences.contains(audience)
        );

        var expirationRequiredValidator =
                new JwtClaimValidator<Instant>(
                        "exp",
                        expiration -> expiration != null
                );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        issuerAndTimeValidator,
                        audienceValidator,
                        expirationRequiredValidator
                )
        );

        return decoder;
    }
}