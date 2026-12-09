package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;

    public AuthController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/me")
    public UserProfile currentUser(
            @AuthenticationPrincipal Object principal
    ) {
        return toProfile(resolveUser(principal));
    }

    @PatchMapping("/me/display-name")
    public UserProfile updateDisplayName(
            @AuthenticationPrincipal Object principal,
            @Valid @RequestBody UpdateDisplayNameRequest request
    ) {
        User user = resolveUser(principal);
        user.setDisplayName(request.displayName().trim());

        return toProfile(userRepository.save(user));
    }

    private User resolveUser(Object principal) {
        if (principal instanceof Jwt jwt) {
            long userId;

            try {
                userId = Long.parseLong(jwt.getSubject());
            } catch (NumberFormatException exception) {
                throw unauthorized();
            }

            if (userId <= 0) {
                throw unauthorized();
            }

            return userRepository.findById(userId)
                    .orElseThrow(AuthController::unauthorized);
        }

        if (principal instanceof OAuth2User oauthUser) {
            Object email = oauthUser.getAttribute("email");

            if (email instanceof String value && !value.isBlank()) {
                return userRepository.findByEmailIgnoreCase(value)
                        .orElseThrow(AuthController::unauthorized);
            }
        }

        throw unauthorized();
    }

    private static UserProfile toProfile(User user) {
        return new UserProfile(
                user.getId(),
                user.getEmail(),
                user.getDisplayName()
        );
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "A valid sign-in is required."
        );
    }

    public record UserProfile(
            Long id,
            String email,
            String displayName
    ) {
    }

    public record UpdateDisplayNameRequest(
            @NotBlank
            @Size(max = 120)
            String displayName
    ) {
    }
}