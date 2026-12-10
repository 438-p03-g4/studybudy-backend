package com.example.studybudybackend.backend.security;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.domain.UserIdentity;
import com.example.studybudybackend.backend.domain.UserIdentity.Provider;
import com.example.studybudybackend.backend.repository.UserIdentityRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserIdentityServiceTests {

    @Mock
    UserRepository userRepository;

    @Mock
    UserIdentityRepository identityRepository;

    private UserIdentityService service;

    @BeforeEach
    void setUp() {
        service = new UserIdentityService(
                userRepository,
                identityRepository
        );
    }

    @Test
    void createsUserAndIdentityForNewAccount() {
        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> {
                    User user = invocation.getArgument(0);
                    user.setId(7L);
                    return user;
                });

        User user = service.resolveVerifiedIdentity(
                Provider.GITHUB,
                "12345",
                "  Linus@Example.com  ",
                "  Linus  "
        );

        var identityCaptor =
                ArgumentCaptor.forClass(UserIdentity.class);

        verify(identityRepository).save(identityCaptor.capture());

        UserIdentity identity = identityCaptor.getValue();

        assertAll(
                () -> assertEquals("linus@example.com", user.getEmail()),
                () -> assertEquals("Linus", user.getDisplayName()),
                () -> assertEquals(Provider.GITHUB, identity.getProvider()),
                () -> assertEquals("12345", identity.getProviderSubject()),
                () -> assertSame(user, identity.getUser())
        );
    }

    @Test
    void existingIdentityKeepsItsUserWhenProviderEmailChanges() {
        User user = new User("old@example.com", "Linus");
        user.setId(7L);

        when(identityRepository.findByProviderAndProviderSubject(
                Provider.GITHUB,
                "12345"
        )).thenReturn(Optional.of(
                new UserIdentity(Provider.GITHUB, "12345", user)
        ));

        User result = service.resolveVerifiedIdentity(
                Provider.GITHUB,
                "12345",
                "new@example.com",
                "New name"
        );

        assertSame(user, result);
        verifyNoInteractions(userRepository);
        verify(identityRepository, never()).save(any(UserIdentity.class));
    }

    @Test
    void rejectsEmailAlreadyUsedByAnotherProvider() {
        User user = new User("linus@example.com", "Linus");
        user.setId(7L);

        when(userRepository.findByEmailIgnoreCase("linus@example.com"))
                .thenReturn(Optional.of(user));

        when(identityRepository.findAllByUser_Id(7L))
                .thenReturn(List.of(
                        new UserIdentity(Provider.GOOGLE, "google-123", user)
                ));

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.resolveVerifiedIdentity(
                        Provider.GITHUB,
                        "github-456",
                        "linus@example.com",
                        "Linus"
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertTrue(exception.getReason().contains("google"));

        verify(userRepository, never()).save(any(User.class));
        verify(identityRepository, never()).save(any(UserIdentity.class));
    }

    @Test
    void linksVerifiedProviderIdentityToLegacyAccountByEmail() {
        User user = new User("linus@example.com", "Linus");
        user.setId(7L);

        when(userRepository.findByEmailIgnoreCase("linus@example.com"))
                .thenReturn(Optional.of(user));

        when(identityRepository.findAllByUser_Id(7L))
                .thenReturn(List.of());

        User result = service.resolveVerifiedIdentity(
                Provider.GITHUB,
                "12345",
                "linus@example.com",
                "Linus"
        );

        var identityCaptor = ArgumentCaptor.forClass(UserIdentity.class);
        assertSame(user, result);
        verify(identityRepository).save(identityCaptor.capture());
        assertAll(
                () -> assertEquals(Provider.GITHUB, identityCaptor.getValue().getProvider()),
                () -> assertEquals("12345", identityCaptor.getValue().getProviderSubject()),
                () -> assertSame(user, identityCaptor.getValue().getUser())
        );
        verify(userRepository, never()).save(any(User.class));
    }
}
