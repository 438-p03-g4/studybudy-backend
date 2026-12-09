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

class GoogleCodeExchangeServiceTests {

    private static final String REDIRECT_URI =
            "http://localhost:8081/auth";

    private static final String VERIFIER = "a".repeat(43);

    private final Deque<MockClientHttpResponse> responses =
            new ArrayDeque<>();

    private final List<String> requestedUrls = new ArrayList<>();
    private final List<String> requestBodies = new ArrayList<>();

    private GoogleIdTokenVerifier verifier;
    private GoogleCodeExchangeService service;

    @BeforeEach
    void setUp() {
        var registration = mock(ClientRegistration.class);

        when(registration.getClientId())
                .thenReturn("test-client.apps.googleusercontent.com");
        when(registration.getClientSecret())
                .thenReturn("test-secret");

        var registrations = mock(ClientRegistrationRepository.class);

        when(registrations.findByRegistrationId("google"))
                .thenReturn(registration);

        verifier = mock(GoogleIdTokenVerifier.class);

        var builder = RestClient.builder()
                .requestInterceptor((request, body, execution) -> {
                    requestedUrls.add(request.getURI().toString());

                    requestBodies.add(
                            new String(body, StandardCharsets.UTF_8)
                    );

                    assertFalse(
                            responses.isEmpty(),
                            "Unexpected HTTP request"
                    );

                    return responses.removeFirst();
                });

        service = new GoogleCodeExchangeService(
                registrations,
                builder,
                verifier,
                REDIRECT_URI
        );
    }

    @Test
    void exchangesCodeAndVerifiesReturnedIdToken() {
        respond(HttpStatus.OK, """
                {
                  "id_token": "signed-google-token",
                  "access_token": "unused-provider-token",
                  "token_type": "Bearer"
                }
                """);

        var expected = new GoogleIdTokenVerifier.VerifiedGoogleIdentity(
                "google-user-123",
                "student@gmail.com",
                "Test Student"
        );

        when(verifier.verify("signed-google-token"))
                .thenReturn(expected);

        var result = exchange();

        assertSame(expected, result);
        verify(verifier).verify("signed-google-token");

        assertEquals(
                List.of("https://oauth2.googleapis.com/token"),
                requestedUrls
        );

        String body = requestBodies.getFirst();

        assertAll(
                () -> assertTrue(body.contains("code=test-code")),
                () -> assertTrue(
                        body.contains("code_verifier=" + VERIFIER)
                ),
                () -> assertTrue(
                        body.contains("client_secret=test-secret")
                ),
                () -> assertTrue(
                        body.contains("grant_type=authorization_code")
                ),
                () -> assertTrue(body.contains(
                        "redirect_uri=http%3A%2F%2Flocalhost%3A8081%2Fauth"
                ))
        );
    }

    @Test
    void rejectsResponseWithoutIdToken() {
        respond(HttpStatus.OK, """
                {"access_token":"provider-token"}
                """);

        assertStatus(HttpStatus.UNAUTHORIZED, this::exchange);
        verifyNoInteractions(verifier);
    }

    @Test
    void rejectsIdentityRejectedByVerifier() {
        respond(HttpStatus.OK, """
                {"id_token":"invalid-google-token"}
                """);

        when(verifier.verify("invalid-google-token"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid Google token."
                ));

        assertStatus(HttpStatus.UNAUTHORIZED, this::exchange);
    }

    @Test
    void rejectsCodeRejectedByGoogle() {
        respond(HttpStatus.BAD_REQUEST, """
                {"error":"invalid_grant"}
                """);

        assertStatus(HttpStatus.UNAUTHORIZED, this::exchange);
        verifyNoInteractions(verifier);
    }

    @Test
    void reportsGoogleServerFailure() {
        respond(HttpStatus.INTERNAL_SERVER_ERROR, """
                {"error":"server_error"}
                """);

        assertStatus(HttpStatus.BAD_GATEWAY, this::exchange);
        verifyNoInteractions(verifier);
    }

    @Test
    void rejectsUnapprovedRedirectBeforeContactingGoogle() {
        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.exchange(
                        "test-code",
                        VERIFIER,
                        "https://unapproved.example/auth"
                )
        );

        assertTrue(requestedUrls.isEmpty());
        verifyNoInteractions(verifier);
    }

    @Test
    void rejectsInvalidVerifierBeforeContactingGoogle() {
        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.exchange(
                        "test-code",
                        "too-short",
                        REDIRECT_URI
                )
        );

        assertTrue(requestedUrls.isEmpty());
        verifyNoInteractions(verifier);
    }

    private GoogleIdTokenVerifier.VerifiedGoogleIdentity exchange() {
        return service.exchange(
                "test-code",
                VERIFIER,
                REDIRECT_URI
        );
    }

    private void assertStatus(
            HttpStatus expected,
            org.junit.jupiter.api.function.Executable action
    ) {
        var exception = assertThrows(
                ResponseStatusException.class,
                action
        );

        assertEquals(expected, exception.getStatusCode());
    }

    private void respond(HttpStatus status, String json) {
        var response = new MockClientHttpResponse(
                json.getBytes(StandardCharsets.UTF_8),
                status
        );

        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        responses.add(response);
    }
}