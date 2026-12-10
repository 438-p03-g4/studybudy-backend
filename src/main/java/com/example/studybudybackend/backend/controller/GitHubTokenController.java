package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.UserIdentity.Provider;
import com.example.studybudybackend.backend.security.GitHubCodeExchangeService;
import com.example.studybudybackend.backend.security.StudyBuddyTokenService;
import com.example.studybudybackend.backend.security.UserIdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class GitHubTokenController {

    private final GitHubCodeExchangeService github;
    private final UserIdentityService identities;
    private final StudyBuddyTokenService tokens;

    public GitHubTokenController(
            GitHubCodeExchangeService github,
            UserIdentityService identities,
            StudyBuddyTokenService tokens
    ) {
        this.github = github;
        this.identities = identities;
        this.tokens = tokens;
    }

    @PostMapping("/github")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody CodeExchangeRequest request
    ) {
        var identity = github.exchange(
                request.code(),
                request.codeVerifier(),
                request.redirectUri()
        );

        var user = identities.resolveVerifiedIdentity(
                Provider.GITHUB,
                identity.providerSubject(),
                identity.email(),
                identity.displayName()
        );

        var token = tokens.issueForUser(user.getId());

        var response = new LoginResponse(
                token.accessToken(),
                token.tokenType(),
                token.expiresIn(),
                new UserProfile(
                        user.getId(),
                        user.getEmail(),
                        user.getDisplayName()
                )
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache")
                .body(response);
    }

    @PostMapping("/github/access-token")
    public ResponseEntity<LoginResponse> loginWithAccessToken(
            @Valid @RequestBody AccessTokenRequest request
    ) {
        var identity = github.verifyAccessToken(request.accessToken());
        var user = identities.resolveVerifiedIdentity(
                Provider.GITHUB,
                identity.providerSubject(),
                identity.email(),
                identity.displayName()
        );

        var token = tokens.issueForUser(user.getId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache")
                .body(new LoginResponse(
                        token.accessToken(),
                        token.tokenType(),
                        token.expiresIn(),
                        new UserProfile(
                                user.getId(),
                                user.getEmail(),
                                user.getDisplayName()
                        )
                ));
    }

    public record AccessTokenRequest(
            @NotBlank @Size(max = 4096) String accessToken
    ) {}

    public record CodeExchangeRequest(
            @NotBlank
            @Size(max = 2048)
            String code,

            @NotBlank
            @Pattern(regexp = "[A-Za-z0-9._~-]{43,128}")
            String codeVerifier,

            @NotBlank
            @Size(max = 2048)
            String redirectUri
    ) {
    }

    public record LoginResponse(
            String accessToken,
            String tokenType,
            long expiresIn,
            UserProfile user
    ) {
    }

    public record UserProfile(
            Long id,
            String email,
            String displayName
    ) {
    }
}
