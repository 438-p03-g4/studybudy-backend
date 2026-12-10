package com.example.studybudybackend.backend.repository;

import com.example.studybudybackend.backend.domain.UserIdentity;
import com.example.studybudybackend.backend.domain.UserIdentity.Provider;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserIdentityRepository
        extends JpaRepository<UserIdentity, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<UserIdentity> findByProviderAndProviderSubject(
            Provider provider,
            String providerSubject
    );

    List<UserIdentity> findAllByUser_Id(Long userId);
}
