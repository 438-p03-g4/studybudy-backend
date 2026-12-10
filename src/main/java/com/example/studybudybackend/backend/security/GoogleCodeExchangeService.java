package com.example.studybudybackend.backend.security;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class GoogleCodeExchangeService {

    private static final Logger log =
            LoggerFactory.getLogger(GoogleCodeExchangeService.class);

    private final RestClient restClient;
    private final GoogleIdTokenVerifier verifier;
    private final String clientId;
    private final String clientSecret;
    private final Set<String> allowedRedirectUris;

    public GoogleCodeExchangeService(
            ClientRegistrationRepository registrations,
            RestClient.Builder builder,
            GoogleIdTokenVerifier verifier,
            @Value(
                    "${app.security.token-issuance.allowed-redirect-uris:"
                            + "http://localhost:8081/auth}"
            )
            String allowedRedirectUris
    ) {
        var registration = registrations.findByRegistrationId("google");

        Assert.notNull(registration, "Google registration is required");
        Assert.hasText(
                registration.getClientId(),
                "Google client ID is required"
        );
        Assert.notNull(verifier, "Google ID token verifier is required");

        this.clientId = registration.getClientId();
        this.clientSecret = registration.getClientSecret();
        this.verifier = verifier;

        this.allowedRedirectUris = Arrays.stream(
                        allowedRedirectUris.split(",")
                )
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.toUnmodifiableSet());

        Assert.notEmpty(
                this.allowedRedirectUris,
                "At least one OAuth redirect URI is required"
        );

        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(15));

        this.restClient = builder
                .requestFactory(requestFactory)
                .build();
    }

    public GoogleIdTokenVerifier.VerifiedGoogleIdentity exchange(
            String code,
            String codeVerifier,
            String redirectUri
    ) {
        if (code == null || code.isBlank() || code.length() > 2048) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid authorization code is required."
            );
        }

        if (codeVerifier == null
                || !codeVerifier.matches("[A-Za-z0-9._~-]{43,128}")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid PKCE code verifier is required."
            );
        }

        if (redirectUri == null
                || !allowedRedirectUris.contains(redirectUri)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The redirect URI is not allowed."
            );
        }

        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", clientId);
        // Native Google clients use PKCE and do not have a client secret.
        // Confidential web clients may still provide one.
        if (clientSecret != null && !clientSecret.isBlank()) {
            form.add("client_secret", clientSecret);
        }
        form.add("code", code);
        form.add("code_verifier", codeVerifier);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        try {
            var response = restClient.post()
                    .uri("https://oauth2.googleapis.com/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(GoogleTokenResponse.class);

            if (response == null
                    || response.error() != null
                    || response.idToken() == null
                    || response.idToken().isBlank()) {
                log.warn(
                        "Google token response did not contain a usable ID token."
                );
                throw unauthorized();
            }

            log.info(
                    "Google code exchange succeeded; validating ID token."
            );

            return verifier.verify(response.idToken());

        } catch (RestClientResponseException exception) {
            log.warn(
                    "Google token endpoint rejected the exchange: HTTP {}",
                    exception.getStatusCode().value()
            );

            if (exception.getStatusCode().is4xxClientError()) {
                throw unauthorized();
            }

            throw unavailable();

        } catch (RestClientException exception) {
            log.warn("Google token endpoint could not be reached or read.");
            throw unavailable();
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Google sign-in could not be verified."
        );
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Google sign-in is temporarily unavailable."
        );
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GoogleTokenResponse(
            @JsonProperty("id_token") String idToken,
            String error
    ) {
    }
}
