package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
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
class StudyGroupJwtSecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Test
    void missingTokenReturns401WithoutCreatingGroupOrMembership()
            throws Exception {

        long groupsBefore = studyGroupRepository.count();
        long membershipsBefore = membershipRepository.count();

        var response = mockMvc.perform(post("/groups")
                        .servletPath("/groups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "JWT Test Group",
                                  "course": "CST438"
                                }
                                """))
                .andReturn()
                .getResponse();

        assertAll(
                () -> assertEquals(
                        401,
                        response.getStatus(),
                        "A request without a bearer token must return 401"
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
    @Test
    void invalidTokenReturns401WithoutCreatingGroupOrMembership()
            throws Exception {

        long groupsBefore = studyGroupRepository.count();
        long membershipsBefore = membershipRepository.count();

        var response = mockMvc.perform(post("/groups")
                        .servletPath("/groups")
                        .header("Authorization", "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "name": "JWT Test Group",
                              "course": "CST438"
                            }
                            """))
                .andReturn()
                .getResponse();

        assertAll(
                () -> assertEquals(401, response.getStatus()),
                () -> assertEquals(
                        groupsBefore,
                        studyGroupRepository.count()
                ),
                () -> assertEquals(
                        membershipsBefore,
                        membershipRepository.count()
                )
        );
    }
}