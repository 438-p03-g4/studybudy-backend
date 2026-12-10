package com.example.studybudybackend.backend.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Set;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "app.security.token-issuance",
        name = "enabled",
        havingValue = "true"
)
public class TokenExchangeSecurityConfig {

    private static final Set<String> TOKEN_ENDPOINTS = Set.of(
            "/auth/github",
            "/auth/github/access-token",
            "/auth/google",
            "/auth/google/id-token"
    );

    @Bean
    @Order(0)
    SecurityFilterChain tokenExchangeSecurityFilterChain(
            HttpSecurity http
    ) throws Exception {
        http
                .securityMatcher(request ->
                        TOKEN_ENDPOINTS.contains(request.getServletPath())
                )
                .cors(Customizer.withDefaults())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth ->
                        auth.anyRequest().permitAll()
                );

        return http.build();
    }
}
