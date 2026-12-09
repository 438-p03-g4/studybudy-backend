package com.example.studybudybackend.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class GoogleTokenExchangeConfig {

    @Bean
    GoogleIdTokenVerifier googleIdTokenVerifier(
            @Value(
                    "${spring.security.oauth2.client.registration.google.client-id}"
            )
            String clientId
    ) {
        return new GoogleIdTokenVerifier(clientId);
    }
}