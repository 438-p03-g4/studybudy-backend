package com.example.studybudybackend.backend.security;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.util.Assert;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

public class StudyBuddyTokenService {

    private final JwtEncoder encoder;
    private final String issuer;
    private final String audience;
    private final Duration lifetime;
    private final Clock clock;

    public StudyBuddyTokenService(
            JwtEncoder encoder,
            String issuer,
            String audience,
            Duration lifetime,
            Clock clock
    ) {
        Assert.notNull(encoder, "JWT encoder is required");
        Assert.hasText(issuer, "JWT issuer must not be blank");
        Assert.hasText(audience, "JWT audience must not be blank");
        Assert.notNull(lifetime, "JWT lifetime is required");
        Assert.isTrue(
                lifetime.getSeconds() >= 1
                        && lifetime.compareTo(Duration.ofHours(1)) <= 0,
                "JWT lifetime must be between one second and one hour"
        );
        Assert.notNull(clock, "Clock is required");

        this.encoder = encoder;
        this.issuer = issuer;
        this.audience = audience;
        this.lifetime = lifetime;
        this.clock = clock;
    }

    public IssuedToken issueForUser(long userId) {
        Assert.isTrue(userId > 0, "User ID must be positive");

        var now = clock.instant();

        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(Long.toString(userId))
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(lifetime))
                .id(UUID.randomUUID().toString())
                .build();

        var header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .type("JWT")
                .build();

        var token = encoder.encode(
                JwtEncoderParameters.from(header, claims)
        );

        return new IssuedToken(
                token.getTokenValue(),
                "Bearer",
                lifetime.getSeconds()
        );
    }

    public record IssuedToken(
            String accessToken,
            String tokenType,
            long expiresIn
    ) {
    }
}
