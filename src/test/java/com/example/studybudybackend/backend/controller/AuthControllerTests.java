package com.example.studybudybackend.backend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.repository.UserRepository;
import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupMessageRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import com.example.studybudybackend.backend.repository.StudySessionRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.core.Authentication;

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
                controller(userRepository).currentUser(principal);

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

        AuthController.UserProfile profile = controller(userRepository)
                .updateDisplayName(
                        principal,
                        new AuthController.UpdateDisplayNameRequest("  New Name  ")
                );

        assertEquals("New Name", user.getDisplayName());
        assertEquals("New Name", profile.displayName());
        verify(userRepository).save(user);
    }

    @Test
    void deletesOnlyTheAuthenticatedUsersData() {
        UserRepository userRepository = mock(UserRepository.class);
        MembershipRepository membershipRepository = mock(MembershipRepository.class);
        StudyGroupMessageRepository messageRepository = mock(StudyGroupMessageRepository.class);
        StudyGroupRepository studyGroupRepository = mock(StudyGroupRepository.class);
        StudySessionRepository studySessionRepository = mock(StudySessionRepository.class);
        User user = new User("student@example.com", "Student");
        user.setId(42L);
        when(userRepository.findByEmailIgnoreCase("student@example.com"))
                .thenReturn(Optional.of(user));

        OAuth2User principal = mock(OAuth2User.class);
        when(principal.getAttribute("email")).thenReturn("student@example.com");

        controller(userRepository, membershipRepository, messageRepository, studyGroupRepository, studySessionRepository)
                .deleteCurrentUser(principal, mock(Authentication.class), mock(jakarta.servlet.http.HttpServletRequest.class), mock(jakarta.servlet.http.HttpServletResponse.class));

        verify(membershipRepository).deleteAllByUser_Id(42L);
        verify(messageRepository).deleteAllByUser_Id(42L);
        verify(studySessionRepository).deleteAllByUser_Id(42L);
        verify(userRepository).delete(user);
    }

    private static AuthController controller(UserRepository userRepository) {
        return controller(userRepository, mock(MembershipRepository.class), mock(StudyGroupMessageRepository.class), mock(StudyGroupRepository.class), mock(StudySessionRepository.class));
    }

    private static AuthController controller(
            UserRepository userRepository,
            MembershipRepository membershipRepository,
            StudyGroupMessageRepository messageRepository,
            StudyGroupRepository studyGroupRepository,
            StudySessionRepository studySessionRepository
    ) {
        return new AuthController(userRepository, membershipRepository, messageRepository, studyGroupRepository, studySessionRepository);
    }
}
