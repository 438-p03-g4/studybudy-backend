package com.example.studybudybackend.backend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.domain.Membership;
import com.example.studybudybackend.backend.domain.StudyGroup;
import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupMessageRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import com.example.studybudybackend.backend.repository.StudySessionRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthControllerTests {

    @Test
    void returnsCurrentUserProfileForOAuthPrincipalEmail() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = new User("student@example.com", "Student Name");
        user.setId(42L);
        when(userRepository.findByEmailIgnoreCase("student@example.com"))
                .thenReturn(Optional.of(user));

        OAuth2User principal = mock(OAuth2User.class);
        when(principal.getAttribute("email")).thenReturn("student@example.com");

        AuthController.UserProfile profile =
                newController(userRepository).currentUser(principal);

        assertEquals(42L, profile.id());
        assertEquals("student@example.com", profile.email());
        assertEquals("Student Name", profile.displayName());
        verify(userRepository).findByEmailIgnoreCase("student@example.com");
    }

    @Test
    void updatesDisplayNameForOAuthPrincipalEmail() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = new User("student@example.com", "Student");
        user.setId(42L);
        when(userRepository.findByEmailIgnoreCase("student@example.com"))
                .thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        OAuth2User principal = mock(OAuth2User.class);
        when(principal.getAttribute("email")).thenReturn("student@example.com");

        AuthController.UserProfile profile = newController(userRepository)
                .updateDisplayName(
                        principal,
                        new AuthController.UpdateDisplayNameRequest("  New Name  ")
                );

        assertEquals("New Name", user.getDisplayName());
        assertEquals("New Name", profile.displayName());
        verify(userRepository).save(user);
    }

    @Test
    void deletesUserDataAndInvalidatesTheSession() {
        UserRepository userRepository = mock(UserRepository.class);
        MembershipRepository membershipRepository = mock(MembershipRepository.class);
        StudyGroupRepository studyGroupRepository = mock(StudyGroupRepository.class);
        StudyGroupMessageRepository messageRepository = mock(StudyGroupMessageRepository.class);
        StudySessionRepository studySessionRepository = mock(StudySessionRepository.class);

        User user = new User("student@example.com", "Student");
        user.setId(42L);
        StudyGroup ownedGroup = new StudyGroup("Owned Group", "CST438");
        ownedGroup.setId(7L);
        StudyGroup joinedGroup = new StudyGroup("Joined Group", "CST499");
        joinedGroup.setId(8L);
        Membership ownerMembership = new Membership(user, ownedGroup);
        ownerMembership.setRole("OWNER");
        Membership memberMembership = new Membership(user, joinedGroup);
        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findAllByUser_IdOrderByJoinedAtDesc(42L))
                .thenReturn(java.util.List.of(ownerMembership, memberMembership));

        OAuth2User principal = mock(OAuth2User.class);
        when(principal.getAttribute("email")).thenReturn("student@example.com");
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        new AuthController(
                userRepository, membershipRepository, studyGroupRepository,
                messageRepository, studySessionRepository
        ).deleteCurrentUser(principal, request, response);

        verify(messageRepository).deleteAllByStudyGroup_IdIn(List.of(7L));
        verify(membershipRepository).deleteAllByStudyGroup_IdIn(List.of(7L));
        verify(studyGroupRepository).deleteAllById(List.of(7L));
        verify(messageRepository).deleteAllByUser_Id(42L);
        verify(membershipRepository).deleteAllByUser_Id(42L);
        verify(studySessionRepository).deleteAllByUser_Id(42L);
        verify(userRepository).delete(user);
    }

    private AuthController newController(UserRepository userRepository) {
        return new AuthController(
                userRepository,
                mock(MembershipRepository.class),
                mock(StudyGroupRepository.class),
                mock(StudyGroupMessageRepository.class),
                mock(StudySessionRepository.class)
        );
    }
}
