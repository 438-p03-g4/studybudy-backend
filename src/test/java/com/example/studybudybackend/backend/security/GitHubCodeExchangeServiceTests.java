package com.example.studybudybackend.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GitHubCodeExchangeServiceTests {

    private static final String REDIRECT_URI =
            "http://localhost:8081/auth";

    private static final String VERIFIER = "a".repeat(43);

    private final Deque<String> responses = new ArrayDeque<>();
    private final List<String> requestedUrls = new ArrayList<>();
    private final List<String> requestBodies = new ArrayList<>();
    private final List<String> authorizationHeaders = new ArrayList<>();

    private GitHubCodeExchangeService service;

    @BeforeEach
    void setUp() {
        var registration = mock(ClientRegistration.class);
        when(registration.getClientId()).thenReturn("test-client");
        when(registration.getClientSecret()).thenReturn("test-secret");

        var registrations = mock(ClientRegistrationRepository.class);
        when(registrations.findByRegistrationId("github"))
                .thenReturn(registration);

        var builder = RestClient.builder()
                .requestInterceptor((request, body, execution) -> {
                    requestedUrls.add(request.getURI().toString());

                    requestBodies.add(
                            new String(body, StandardCharsets.UTF_8)
                    );

                    authorizationHeaders.add(
                            request.getHeaders().getFirst("Authorization")
                    );

                    assertFalse(
                            responses.isEmpty(),
                            "Unexpected HTTP request"
                    );

                    var response = new MockClientHttpResponse(
                            responses.removeFirst()
                                    .getBytes(StandardCharsets.UTF_8),
                            HttpStatus.OK
                    );

                    response.getHeaders()
                            .setContentType(MediaType.APPLICATION_JSON);

                    return response;
                });

        service = new GitHubCodeExchangeService(
                registrations,
                builder,
                REDIRECT_URI
        );
    }

    @Test
    void exchangesCodeAndReturnsVerifiedGitHubIdentity() {
        addSuccessfulResponses(true);

        var identity = service.exchange(
                "test-code",
                VERIFIER,
                REDIRECT_URI
        );

        assertAll(
                () -> assertEquals(
                        "12345",
                        identity.providerSubject()
                ),
                () -> assertEquals(
                        "linus@example.com",
                        identity.email()
                ),
                () -> assertEquals("linus", identity.displayName()),
                () -> assertEquals(
                        List.of(
                                "https://github.com/login/oauth/access_token",
                                "https://api.github.com/user",
                                "https://api.github.com/user/emails"
                        ),
                        requestedUrls
                ),
                () -> assertTrue(
                        requestBodies.getFirst()
                                .contains("code_verifier=" + VERIFIER)
                ),
                () -> assertTrue(
                        requestBodies.getFirst()
                                .contains("client_id=test-client")
                ),
                () -> assertTrue(
                        requestBodies.getFirst()
                                .contains("code=test-code")
                ),
                () -> assertTrue(
                        requestBodies.getFirst().contains(
                                "redirect_uri=http%3A%2F%2Flocalhost%3A8081%2Fauth"
                        )
                ),
                () -> assertEquals(
                        "Bearer provider-token",
                        authorizationHeaders.get(1)
                ),
                () -> assertEquals(
                        "Bearer provider-token",
                        authorizationHeaders.get(2)
                ),
                () -> assertTrue(responses.isEmpty())
        );
    }

    @Test
    void rejectsUnverifiedEmail() {
        addSuccessfulResponses(false);

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.exchange(
                        "test-code",
                        VERIFIER,
                        REDIRECT_URI
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    @Test
    void rejectsAuthorizationCodeRejectedByGitHub() {
        responses.add("""
                {"error":"bad_verification_code"}
                """);

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.exchange(
                        "expired-code",
                        VERIFIER,
                        REDIRECT_URI
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        assertEquals(1, requestedUrls.size());
    }

    @Test
    void rejectsUnapprovedRedirectBeforeContactingGitHub() {
        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.exchange(
                        "test-code",
                        VERIFIER,
                        "https://unapproved.example/auth"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertTrue(requestedUrls.isEmpty());
    }

    @Test
    void rejectsInvalidVerifierBeforeContactingGitHub() {
        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.exchange(
                        "test-code",
                        "too-short",
                        REDIRECT_URI
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertTrue(requestedUrls.isEmpty());
    }

    private void addSuccessfulResponses(boolean verified) {
        responses.add("""
                {
                  "access_token": "provider-token",
                  "token_type": "bearer",
                  "scope": "read:user,user:email"
                }
                """);

        responses.add("""
                {"id":12345,"login":"linus","extra_field":"ignored"}
                """);

        responses.add("""
                [
                  {
                    "email":"linus@example.com",
                    "primary":true,
                    "verified":%s
                  }
                ]
                """.formatted(verified));
    }
}