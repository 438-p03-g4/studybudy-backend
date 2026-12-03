package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.domain.Membership;
import com.example.studybudybackend.backend.repository.MembershipRepository;
import com.example.studybudybackend.backend.repository.StudyGroupMessageRepository;
import com.example.studybudybackend.backend.repository.StudyGroupRepository;
import com.example.studybudybackend.backend.repository.StudySessionRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final StudyGroupMessageRepository messageRepository;
    private final StudySessionRepository studySessionRepository;

    public AuthController(
            UserRepository userRepository,
            MembershipRepository membershipRepository,
            StudyGroupRepository studyGroupRepository,
            StudyGroupMessageRepository messageRepository,
            StudySessionRepository studySessionRepository
    ) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.messageRepository = messageRepository;
        this.studySessionRepository = studySessionRepository;
    }

    @GetMapping("/me")
    public UserProfile currentUser(@AuthenticationPrincipal OAuth2User principal) {
        User user = userRepository
                .findByEmailIgnoreCase(principal.getAttribute("email"))
                .orElseThrow();

        return new UserProfile(user.getId(), user.getEmail(), user.getDisplayName());
    }

    @PatchMapping("/me/display-name")
    public UserProfile updateDisplayName(
            @AuthenticationPrincipal OAuth2User principal,
            @Valid @RequestBody UpdateDisplayNameRequest request
    ) {
        User user = userRepository
                .findByEmailIgnoreCase(principal.getAttribute("email"))
                .orElseThrow();

        user.setDisplayName(request.displayName().trim());
        User savedUser = userRepository.save(user);
        return new UserProfile(savedUser.getId(), savedUser.getEmail(), savedUser.getDisplayName());
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteCurrentUser(
            @AuthenticationPrincipal OAuth2User principal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        User user = authenticatedUser(principal);
        List<Membership> memberships = membershipRepository
                .findAllByUser_IdOrderByJoinedAtDesc(user.getId());
        List<Long> ownedGroupIds = memberships.stream()
                .filter(membership -> "OWNER".equals(membership.getRole()))
                .map(membership -> membership.getStudyGroup().getId())
                .toList();

        if (!ownedGroupIds.isEmpty()) {
            messageRepository.deleteAllByStudyGroup_IdIn(ownedGroupIds);
            membershipRepository.deleteAllByStudyGroup_IdIn(ownedGroupIds);
            studyGroupRepository.deleteAllById(ownedGroupIds);
        }

        messageRepository.deleteAllByUser_Id(user.getId());
        membershipRepository.deleteAllByUser_Id(user.getId());
        studySessionRepository.deleteAllByUser_Id(user.getId());
        userRepository.delete(user);

        new SecurityContextLogoutHandler().logout(request, response, null);
    }

    private User authenticatedUser(OAuth2User principal) {
        String email = principal == null ? null : principal.getAttribute("email");
        if (email == null || email.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "The authenticated user email is missing."
            );
        }
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "The authenticated user could not be found."
                ));
    }

    public record UserProfile(Long id, String email, String displayName) {}

    public record UpdateDisplayNameRequest(
            @NotBlank @Size(max = 120) String displayName
    ) {}
}
