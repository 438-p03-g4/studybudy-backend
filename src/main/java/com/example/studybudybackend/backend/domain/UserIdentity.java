package com.example.studybudybackend.backend.domain;

import jakarta.persistence.*;
import org.springframework.util.Assert;

@Entity
@Table(
        name = "user_identity",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_identity_provider_subject",
                columnNames = {"provider", "provider_subject"}
        )
)
public class UserIdentity {

    public enum Provider {
        GOOGLE,
        GITHUB
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private Provider provider;

    @Column(
            name = "provider_subject",
            nullable = false,
            updatable = false,
            length = 255
    )
    private String providerSubject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    protected UserIdentity() {
        // Required by JPA.
    }

    public UserIdentity(
            Provider provider,
            String providerSubject,
            User user
    ) {
        Assert.notNull(provider, "Provider is required");
        Assert.hasText(providerSubject, "Provider subject is required");
        Assert.isTrue(
                providerSubject.length() <= 255,
                "Provider subject must not exceed 255 characters"
        );
        Assert.notNull(user, "User is required");

        this.provider = provider;
        this.providerSubject = providerSubject;
        this.user = user;
    }

    public Long getId() {
        return id;
    }

    public Provider getProvider() {
        return provider;
    }

    public String getProviderSubject() {
        return providerSubject;
    }

    public User getUser() {
        return user;
    }
}