package com.example.studybudybackend.backend.security;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class GitHubCodeExchangeService {

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final Set<String> allowedRedirectUris;

    public GitHubCodeExchangeService(
            ClientRegistrationRepository registrations,
            RestClient.Builder builder,
            @Value(
                    "${app.security.token-issuance.allowed-redirect-uris:"
                            + "http://localhost:8081/auth}"
            )
            String allowedRedirectUris
    ) {
        var registration = registrations.findByRegistrationId("github");

        Assert.notNull(registration, "GitHub registration is required");
        Assert.hasText(registration.getClientId(), "GitHub client ID is required");
        this.clientId = registration.getClientId();
        this.clientSecret = registration.getClientSecret();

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

    public VerifiedGitHubIdentity exchange(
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

        if (redirectUri == null || !allowedRedirectUris.contains(redirectUri)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The redirect URI is not allowed."
            );
        }

        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", clientId);
        if (clientSecret != null && !clientSecret.isBlank()) {
            form.add("client_secret", clientSecret);
        }
        form.add("code", code);
        form.add("code_verifier", codeVerifier);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        try {
            var token = restClient.post()
                    .uri("https://github.com/login/oauth/access_token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(GitHubTokenResponse.class);

            if (token == null
                    || token.error() != null
                    || token.accessToken() == null
                    || token.accessToken().isBlank()
                    || !"bearer".equalsIgnoreCase(token.tokenType())) {
                throw unauthorized();
            }

            return fetchIdentity(token.accessToken());
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                throw unauthorized();
            }
            throw unavailable();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    public VerifiedGitHubIdentity verifyAccessToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank() || accessToken.length() > 4096) {
            throw unauthorized();
        }
        try {
            return fetchIdentity(accessToken);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                throw unauthorized();
            }
            throw unavailable();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private VerifiedGitHubIdentity fetchIdentity(String accessToken) {
            var profile = restClient.get()
                    .uri("https://api.github.com/user")
                    .headers(headers -> {
                        headers.setBearerAuth(accessToken);
                        headers.set("User-Agent", "StudyBuddy");
                    })
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(GitHubProfile.class);

            var emails = restClient.get()
                    .uri("https://api.github.com/user/emails")
                    .headers(headers -> {
                        headers.setBearerAuth(accessToken);
                        headers.set("User-Agent", "StudyBuddy");
                    })
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(new ParameterizedTypeReference<
                            List<GitHubEmail>>() {});

            if (profile == null || profile.id() <= 0 || emails == null) {
                throw unauthorized();
            }

            var email = emails.stream()
                    .filter(item -> item.primary() && item.verified())
                    .map(GitHubEmail::email)
                    .filter(value -> value != null && !value.isBlank())
                    .findFirst()
                    .orElseThrow(GitHubCodeExchangeService::unauthorized);

            return new VerifiedGitHubIdentity(
                    Long.toString(profile.id()),
                    email,
                    profile.login()
            );
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "GitHub sign-in failed or no primary verified email is available."
        );
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "GitHub sign-in is temporarily unavailable."
        );
    }

    public record VerifiedGitHubIdentity(
            String providerSubject,
            String email,
            String displayName
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GitHubTokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("token_type") String tokenType,
            String error
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GitHubProfile(long id, String login) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GitHubEmail(
            String email,
            boolean primary,
            boolean verified
    ) {
    }
}
