package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.security.GoogleCodeExchangeService;
import com.example.studybudybackend.backend.security.GoogleIdTokenVerifier;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.repository.UserIdentityRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import com.example.studybudybackend.backend.security.GitHubCodeExchangeService;
import com.example.studybudybackend.backend.security.GitHubCodeExchangeService.VerifiedGitHubIdentity;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.security.group-jwt.enabled=true",
        "app.security.token-issuance.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:github-token-tests;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.security.oauth2.client.registration.google.client-id=test-google",
        "spring.security.oauth2.client.registration.google.client-secret=test-secret",
        "spring.security.oauth2.client.registration.github.client-id=test-github",
        "spring.security.oauth2.client.registration.github.client-secret=test-secret"
})
@AutoConfigureMockMvc
@Transactional
class GitHubTokenControllerTests {

    private static final KeyPair KEY_PAIR = generateKeyPair();

    private static final Path PUBLIC_KEY = writeKey(
            "PUBLIC KEY",
            KEY_PAIR.getPublic()
    );

    private static final Path PRIVATE_KEY = writeKey(
            "PRIVATE KEY",
            KEY_PAIR.getPrivate()
    );

    private static final String LOGIN_BODY = """
            {
              "code": "test-code",
              "codeVerifier": "%s",
              "redirectUri": "http://localhost:8081/auth"
            }
            """.formatted("a".repeat(43));

    @DynamicPropertySource
    static void configureJwt(DynamicPropertyRegistry registry) {
        registry.add(
                "app.security.group-jwt.public-key-location",
                () -> PUBLIC_KEY.toUri().toString()
        );
        registry.add(
                "app.security.token-issuance.private-key-location",
                () -> PRIVATE_KEY.toUri().toString()
        );
        registry.add(
                "app.security.group-jwt.issuer",
                () -> "https://studybuddy.test"
        );
        registry.add(
                "app.security.group-jwt.audience",
                () -> "studybuddy-api"
        );
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    UserIdentityRepository identityRepository;

    @MockitoBean
    GitHubCodeExchangeService github;
    @MockitoBean
    GoogleCodeExchangeService google;
    @Test
    void loginReturnsTokenThatCanCreateGroup() throws Exception {
        mockSuccessfulGitHubLogin();

        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        var result = mockMvc.perform(post("/auth/github")
                        .servletPath("/auth/github")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email")
                        .value("login-test@example.com"))
                .andReturn();

        assertNull(result.getRequest().getSession(false));
        assertEquals(usersBefore + 1, userRepository.count());
        assertEquals(identitiesBefore + 1, identityRepository.count());

        String token = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.accessToken"

        );
        mockMvc.perform(get("/api/auth/me")
                        .servletPath("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email")
                        .value("login-test@example.com"))
                .andExpect(jsonPath("$.displayName")
                        .value("Linus"));

        mockMvc.perform(post("/groups")
                        .servletPath("/groups")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "JWT Login Test Group",
                                  "course": "CST438"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name")
                        .value("JWT Login Test Group"));
    }

    @Test
    void invalidInputDoesNotContactGitHub() throws Exception {
        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        mockMvc.perform(post("/auth/github")
                        .servletPath("/auth/github")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "",
                                  "codeVerifier": "short",
                                  "redirectUri": "http://localhost:8081/auth"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(github);
        assertEquals(usersBefore, userRepository.count());
        assertEquals(identitiesBefore, identityRepository.count());
    }

    @Test
    void rejectedGitHubLoginDoesNotCreateUser() throws Exception {
        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        when(github.exchange(anyString(), anyString(), anyString()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "GitHub sign-in failed."
                ));

        mockMvc.perform(post("/auth/github")
                        .servletPath("/auth/github")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized());

        assertEquals(usersBefore, userRepository.count());
        assertEquals(identitiesBefore, identityRepository.count());
    }
    @Test
    void googleLoginReturnsTokenForCurrentUser() throws Exception {
        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        when(google.exchange(
                "test-code",
                "a".repeat(43),
                "http://localhost:8081/auth"
        )).thenReturn(
                new GoogleIdTokenVerifier.VerifiedGoogleIdentity(
                        "google-controller-test-123",
                        "google-login-test@example.com",
                        "Google Student"
                )
        );

        var result = mockMvc.perform(post("/auth/google")
                        .servletPath("/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email")
                        .value("google-login-test@example.com"))
                .andReturn();

        assertNull(result.getRequest().getSession(false));
        assertEquals(usersBefore + 1, userRepository.count());
        assertEquals(identitiesBefore + 1, identityRepository.count());

        String token = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.accessToken"
        );

        mockMvc.perform(get("/api/auth/me")
                        .servletPath("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email")
                        .value("google-login-test@example.com"))
                .andExpect(jsonPath("$.displayName")
                        .value("Google Student"));
    }

    @Test
    void rejectedGoogleLoginDoesNotCreateUser() throws Exception {
        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        when(google.exchange(anyString(), anyString(), anyString()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Google sign-in failed."
                ));

        mockMvc.perform(post("/auth/google")
                        .servletPath("/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized());

        verify(google).exchange(
                "test-code",
                "a".repeat(43),
                "http://localhost:8081/auth"
        );

        assertEquals(usersBefore, userRepository.count());
        assertEquals(identitiesBefore, identityRepository.count());
    }

    @Test
    void invalidGoogleInputDoesNotContactProvider() throws Exception {
        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        mockMvc.perform(post("/auth/google")
                        .servletPath("/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(google);
        assertEquals(usersBefore, userRepository.count());
        assertEquals(identitiesBefore, identityRepository.count());
    }
    @Test
    void existingLegacyAccountIsLinkedAndReceivesTokenForSameUser()
            throws Exception {
        User existingUser = userRepository.saveAndFlush(
                new User("login-test@example.com", "Existing user")
        );

        mockSuccessfulGitHubLogin();

        long usersBefore = userRepository.count();
        long identitiesBefore = identityRepository.count();

        mockMvc.perform(post("/auth/github")
                        .servletPath("/auth/github")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.id").value(existingUser.getId()))
                .andExpect(jsonPath("$.user.email")
                        .value("login-test@example.com"));

        assertEquals(usersBefore, userRepository.count());
        assertEquals(identitiesBefore + 1, identityRepository.count());
        var linkedIdentity = identityRepository
                .findAllByUser_Id(existingUser.getId())
                .getFirst();
        assertEquals("GITHUB", linkedIdentity.getProvider().name());
        assertEquals("github-test-123", linkedIdentity.getProviderSubject());
    }

    private void mockSuccessfulGitHubLogin() {
        when(github.exchange(
                "test-code",
                "a".repeat(43),
                "http://localhost:8081/auth"
        )).thenReturn(new VerifiedGitHubIdentity(
                "github-test-123",
                "login-test@example.com",
                "Linus"
        ));
    }

    private static KeyPair generateKeyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Cannot generate test keys",
                    exception
            );
        }
    }

    private static Path writeKey(String label, Key key) {
        try {
            var file = Files.createTempFile("github-login-test-", ".pem");
            file.toFile().deleteOnExit();

            var encoded = Base64.getMimeEncoder(
                    64,
                    new byte[]{'\n'}
            ).encodeToString(key.getEncoded());

            Files.writeString(
                    file,
                    "-----BEGIN " + label + "-----\n"
                            + encoded
                            + "\n-----END " + label + "-----\n"
            );

            return file;
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Cannot write test key",
                    exception
            );
        }
    }
}
