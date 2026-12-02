package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.Membership;
import com.example.studybudybackend.backend.domain.StudyGroup;
import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StudyGroupJwtPrincipalTests {

    private StudyGroupRepository groupRepository;
    private MembershipRepository membershipRepository;
    private UserRepository userRepository;
    private StudyGroupController controller;

    @BeforeEach
    void setUp() {
        groupRepository = mock(StudyGroupRepository.class);
        membershipRepository = mock(MembershipRepository.class);
        userRepository = mock(UserRepository.class);

        controller = new StudyGroupController(
                groupRepository,
                membershipRepository,
                userRepository
        );
    }

    @Test
    void createsGroupForUserIdentifiedByJwtSubject() {
        User creator = new User("student@example.com", "Student");
        creator.setId(7L);

        when(userRepository.findById(7L))
                .thenReturn(Optional.of(creator));

        when(groupRepository.save(any(StudyGroup.class)))
                .thenAnswer(invocation -> {
                    StudyGroup group = invocation.getArgument(0);
                    group.setId(42L);
                    return group;
                });

        var response = controller.createGroup(
                validRequest(),
                principal("7")
        );

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(42L, response.getBody().id());

        var membershipCaptor =
                ArgumentCaptor.forClass(Membership.class);

        verify(membershipRepository).save(membershipCaptor.capture());

        Membership membership = membershipCaptor.getValue();

        assertSame(creator, membership.getUser());
        assertEquals("OWNER", membership.getRole());
        assertEquals(42L, membership.getStudyGroup().getId());

        verify(userRepository).findById(7L);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void rejectsUnknownLocalUserWithoutSaving() {
        when(userRepository.findById(999L))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.createGroup(
                        validRequest(),
                        principal("999")
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(groupRepository, membershipRepository);
    }

    @Test
    void rejectsInvalidSubjectsWithoutDatabaseAccess() {
        for (String subject : List.of(
                "not-a-user-id",
                "0",
                "-1",
                "9223372036854775808"
        )) {
            var exception = assertThrows(
                    ResponseStatusException.class,
                    () -> controller.createGroup(
                            validRequest(),
                            principal(subject)
                    )
            );

            assertEquals(
                    HttpStatus.UNAUTHORIZED,
                    exception.getStatusCode()
            );
        }

        verifyNoInteractions(
                userRepository,
                groupRepository,
                membershipRepository
        );
    }

    @Test
    void rejectsMissingSubjectWithoutDatabaseAccess() {
        Jwt jwt = Jwt.withTokenValue("controller-test-token")
                .header("alg", "RS256")
                .claim("iss", "https://studybuddy.test")
                .build();

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.createGroup(validRequest(), jwt)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verifyNoInteractions(
                userRepository,
                groupRepository,
                membershipRepository
        );
    }

    @Test
    void rejectsMissingPrincipalWithoutDatabaseAccess() {
        var exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.createGroup(validRequest(), null)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verifyNoInteractions(
                userRepository,
                groupRepository,
                membershipRepository
        );
    }

    private StudyGroupController.CreateGroupRequest validRequest() {
        return new StudyGroupController.CreateGroupRequest(
                "JWT Study Group",
                "CST438",
                null,
                null
        );
    }

    // Controller unit tests only: signature validation is tested separately.
    private Jwt principal(String subject) {
        return Jwt.withTokenValue("controller-test-token")
                .header("alg", "RS256")
                .subject(subject)
                .build();
    }
}