package com.example.studybudybackend.backend.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public class GoogleIdTokenVerifier {

    private static final Set<String> TRUSTED_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );

    private final String clientId;
    private final NimbusJwtDecoder decoder;

    public GoogleIdTokenVerifier(String clientId) {
        this(
                clientId,
                NimbusJwtDecoder.withJwkSetUri(
                                "https://www.googleapis.com/oauth2/v3/certs"
                        )
                        .jwsAlgorithm(SignatureAlgorithm.RS256)
                        .build()
        );
    }

    GoogleIdTokenVerifier(
            String clientId,
            NimbusJwtDecoder decoder
    ) {
        Assert.hasText(clientId, "Google client ID is required");
        Assert.notNull(decoder, "Google token decoder is required");

        this.clientId = clientId;
        this.decoder = decoder;

        var issuerValidator = new JwtClaimValidator<String>(
                "iss",
                issuer -> issuer != null
                        && TRUSTED_ISSUERS.contains(issuer)
        );

        var audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                audiences -> audiences != null
                        && audiences.contains(clientId)
        );

        var expirationRequired = new JwtClaimValidator<Instant>(
                "exp",
                expiration -> expiration != null
        );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefault(),
                        issuerValidator,
                        audienceValidator,
                        expirationRequired
                )
        );
    }

    public VerifiedGoogleIdentity verify(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw unauthorized();
        }

        Jwt jwt;

        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException exception) {
            throw unauthorized();
        }

        Object subjectValue = jwt.getClaims().get("sub");
        Object emailValue = jwt.getClaims().get("email");

        if (!(subjectValue instanceof String subject)
                || subject.isBlank()
                || subject.length() > 255) {
            throw unauthorized();
        }

        if (!(emailValue instanceof String email)
                || email.isBlank()
                || email.length() > 320
                || !Boolean.TRUE.equals(
                jwt.getClaims().get("email_verified")
        )) {
            throw unauthorized();
        }

        Object authorizedParty = jwt.getClaims().get("azp");

        if (authorizedParty != null
                && !clientId.equals(authorizedParty)) {
            throw unauthorized();
        }

        if (jwt.getAudience().size() > 1 && authorizedParty == null) {
            throw unauthorized();
        }

        Object nameValue = jwt.getClaims().get("name");
        String displayName = nameValue instanceof String name
                ? name
                : "";

        return new VerifiedGoogleIdentity(
                subject,
                email,
                displayName
        );
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Google sign-in failed or the email is not verified."
        );
    }

    public record VerifiedGoogleIdentity(
            String providerSubject,
            String email,
            String displayName
    ) {
    }
}