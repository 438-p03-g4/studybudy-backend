package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.controller.GitHubTokenController.CodeExchangeRequest;
import com.example.studybudybackend.backend.controller.GitHubTokenController.LoginResponse;
import com.example.studybudybackend.backend.controller.GitHubTokenController.UserProfile;
import com.example.studybudybackend.backend.domain.UserIdentity.Provider;
import com.example.studybudybackend.backend.security.GoogleCodeExchangeService;
import com.example.studybudybackend.backend.security.GoogleIdTokenVerifier;
import com.example.studybudybackend.backend.security.StudyBuddyTokenService;
import com.example.studybudybackend.backend.security.UserIdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
public class GoogleTokenController {

    private final GoogleCodeExchangeService google;
    private final GoogleIdTokenVerifier googleIdTokens;
    private final UserIdentityService identities;
    private final StudyBuddyTokenService tokens;

    public GoogleTokenController(
            GoogleCodeExchangeService google,
            GoogleIdTokenVerifier googleIdTokens,
            UserIdentityService identities,
            StudyBuddyTokenService tokens
    ) {
        this.google = google;
        this.googleIdTokens = googleIdTokens;
        this.identities = identities;
        this.tokens = tokens;
    }

    @PostMapping("/google")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody CodeExchangeRequest request
    ) {
        var identity = google.exchange(
                request.code(),
                request.codeVerifier(),
                request.redirectUri()
        );

        var user = identities.resolveVerifiedIdentity(
                Provider.GOOGLE,
                identity.providerSubject(),
                identity.email(),
                identity.displayName()
        );

        return responseFor(user);
    }

    @PostMapping("/google/id-token")
    public ResponseEntity<LoginResponse> loginWithIdToken(
            @Valid @RequestBody IdTokenRequest request
    ) {
        var identity = googleIdTokens.verify(request.idToken());
        var user = identities.resolveVerifiedIdentity(
                Provider.GOOGLE,
                identity.providerSubject(),
                identity.email(),
                identity.displayName()
        );

        return responseFor(user);
    }

    private ResponseEntity<LoginResponse> responseFor(
            com.example.studybudybackend.backend.domain.User user
    ) {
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

    public record IdTokenRequest(
            @NotBlank @Size(max = 8192) String idToken
    ) {}
}
