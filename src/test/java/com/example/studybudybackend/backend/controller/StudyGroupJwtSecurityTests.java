package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import com.example.studybudybackend.backend.security.JwtTestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "app.security.group-jwt.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:group-jwt-security;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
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
@Import(StudyGroupJwtSecurityTests.TestJwtConfiguration.class)
@Transactional
class StudyGroupJwtSecurityTests {

    private static final String VALID_BODY = """
            {
              "name": "JWT Test Group",
              "course": "CST438",
              "description": "Security integration test"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private UserRepository userRepository;

    private Long userId;

    @BeforeEach
    void createTestUser() {
        User user = userRepository.saveAndFlush(
                new User(
                        "jwt-" + UUID.randomUUID() + "@example.com",
                        "JWT Test Student"
                )
        );

        userId = user.getId();
    }

    @Test
    void validTokenCreatesGroupAndOwnerMembership() throws Exception {
        long groupsBefore = studyGroupRepository.count();
        long membershipsBefore = membershipRepository.count();

        var response = mockMvc.perform(post("/groups")
                        .servletPath("/groups")
                        .header(
                                "Authorization",
                                "Bearer " + JwtTestTokens.validToken(userId)
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andReturn()
                .getResponse();

        assertEquals(201, response.getStatus());

        var groups = studyGroupRepository.searchByCourse("CST438")
                .stream()
                .filter(group -> "JWT Test Group".equals(group.getName()))
                .toList();

        assertEquals(1, groups.size());

        var group = groups.getFirst();

        var owners = membershipRepository.findAll()
                .stream()
                .filter(membership ->
                        group.getId().equals(
                                membership.getStudyGroup().getId()
                        ))
                .toList();

        assertAll(
                () -> assertEquals(
                        groupsBefore + 1,
                        studyGroupRepository.count()
                ),
                () -> assertEquals(
                        membershipsBefore + 1,
                        membershipRepository.count()
                ),
                () -> assertEquals(
                        "Security integration test",
                        group.getDescription()
                ),
                () -> assertEquals(1, owners.size())
        );

        assertEquals("OWNER", owners.getFirst().getRole());
        assertEquals(userId, owners.getFirst().getUser().getId());
    }

    @Test
    void missingTokenReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected(null, VALID_BODY, 401);
    }

    @Test
    void malformedTokenReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected("invalid-token", VALID_BODY, 401);
    }

    @Test
    void expiredTokenReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected(
                JwtTestTokens.expiredToken(userId),
                VALID_BODY,
                401
        );
    }

    @Test
    void invalidSignatureReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected(
                JwtTestTokens.invalidSignatureToken(userId),
                VALID_BODY,
                401
        );
    }

    @Test
    void wrongIssuerReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected(
                JwtTestTokens.wrongIssuerToken(userId),
                VALID_BODY,
                401
        );
    }

    @Test
    void wrongAudienceReturns401WithoutDatabaseChanges() throws Exception {
        assertRejected(
                JwtTestTokens.wrongAudienceToken(userId),
                VALID_BODY,
                401
        );
    }

    @Test
    void validTokenWithInvalidInputReturns400() throws Exception {
        assertRejected(
                JwtTestTokens.validToken(userId),
                """
                        {
                          "name": "   ",
                          "course": "CST438"
                        }
                        """,
                400
        );
    }

    private void assertRejected(
            String token,
            String body,
            int expectedStatus
    ) throws Exception {
        long groupsBefore = studyGroupRepository.count();
        long membershipsBefore = membershipRepository.count();

        var request = post("/groups")
                .servletPath("/groups")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);

        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }

        var response = mockMvc.perform(request)
                .andReturn()
                .getResponse();

        assertAll(
                () -> assertEquals(
                        expectedStatus,
                        response.getStatus()
                ),
                () -> assertEquals(
                        groupsBefore,
                        studyGroupRepository.count(),
                        "Rejected requests must not create groups"
                ),
                () -> assertEquals(
                        membershipsBefore,
                        membershipRepository.count(),
                        "Rejected requests must not create memberships"
                )
        );
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfiguration {

        @Bean
        @Primary
        JwtDecoder groupTestJwtDecoder() {
            var decoder = NimbusJwtDecoder
                    .withPublicKey(JwtTestTokens.publicKey())
                    .build();

            var issuerValidator = JwtValidators
                    .createDefaultWithIssuer(JwtTestTokens.ISSUER);

            var audienceValidator = new JwtClaimValidator<List<String>>(
                    "aud",
                    audiences -> audiences != null
                            && audiences.contains(JwtTestTokens.AUDIENCE)
            );

            decoder.setJwtValidator(
                    new DelegatingOAuth2TokenValidator<>(
                            issuerValidator,
                            audienceValidator
                    )
            );

            return decoder;
        }
    }
}
