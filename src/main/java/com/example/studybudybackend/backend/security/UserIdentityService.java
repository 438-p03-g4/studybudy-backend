package com.example.studybudybackend.backend.security;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.domain.UserIdentity;
import com.example.studybudybackend.backend.domain.UserIdentity.Provider;
import com.example.studybudybackend.backend.repository.UserIdentityRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class UserIdentityService {

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;

    public UserIdentityService(
            UserRepository userRepository,
            UserIdentityRepository identityRepository
    ) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
    }

    @Transactional
    public User resolveVerifiedIdentity(
            Provider provider,
            String providerSubject,
            String verifiedEmail,
            String displayName
    ) {
        Assert.notNull(provider, "Provider is required");
        Assert.hasText(providerSubject, "Provider subject is required");
        Assert.isTrue(
                providerSubject.length() <= 255,
                "Provider subject is too long"
        );
        Assert.hasText(verifiedEmail, "Verified email is required");

        String email = verifiedEmail.strip().toLowerCase(Locale.ROOT);

        Assert.isTrue(
                email.length() <= 320,
                "Email is too long"
        );

        var existingIdentity =
                identityRepository.findByProviderAndProviderSubject(
                        provider,
                        providerSubject
                );

        if (existingIdentity.isPresent()) {
            return existingIdentity.get().getUser();
        }

        var existingUser = userRepository.findByEmailIgnoreCase(email);

        if (existingUser.isPresent()) {
            var identities = identityRepository.findAllByUser_Id(
                    existingUser.get().getId()
            );

            if (identities.isEmpty()) {
                // Legacy OAuth accounts were stored by email before provider
                // identities were persisted. The caller only supplies this
                // value after verifying the provider's email, so attach this
                // provider subject to the existing account on first JWT sign-in.
                identityRepository.save(
                        new UserIdentity(provider, providerSubject, existingUser.get())
                );
                return existingUser.get();
            }

            String existingProvider = identities.getFirst()
                    .getProvider()
                    .name()
                    .toLowerCase(Locale.ROOT);

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An account already uses this email. "
                            + "Sign in with the original "
                            + existingProvider + " account."
            );
        }

        String name = displayName == null ? "" : displayName.strip();

        if (name.isBlank()) {
            name = "StudyBuddy user";
        }

        if (name.length() > 120) {
            name = name.substring(0, 120);
        }

        User user = userRepository.save(new User(email, name));

        identityRepository.save(
                new UserIdentity(provider, providerSubject, user)
        );

        return user;
    }
}
