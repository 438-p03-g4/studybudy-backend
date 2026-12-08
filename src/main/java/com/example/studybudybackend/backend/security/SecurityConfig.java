package com.example.studybudybackend.backend.security;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            GoogleOidcUserService googleUserService,
            GitHubOAuth2UserService githubUserService,
            ObjectProvider<JwtDecoder> jwtDecoders,
            @Value("${app.frontend-success-url}")
            String frontendSuccessUrl
    ) throws Exception {
        RequestMatcher apiRequest = request ->
                request.getServletPath().startsWith("/api/");

        http
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/error",
                                "/oauth2/**",
                                "/login/**",
                                "/actuator/health"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new HttpStatusEntryPoint(
                                        HttpStatus.UNAUTHORIZED
                                ),
                                apiRequest
                        )
                )
                .oauth2Login(oauth -> oauth
                        .userInfoEndpoint(userInfo -> userInfo
                                .oidcUserService(googleUserService)
                                .userService(githubUserService)
                        )
                        .defaultSuccessUrl(frontendSuccessUrl, true)
                );

        JwtDecoder decoder = jwtDecoders.getIfAvailable();

        if (decoder != null) {
            http
                    .oauth2ResourceServer(resourceServer ->
                            resourceServer.jwt(jwt ->
                                    jwt.decoder(decoder)
                            )
                    )
                    .csrf(csrf -> csrf.ignoringRequestMatchers(
                            request -> {
                                String authorization =
                                        request.getHeader("Authorization");

                                return authorization != null
                                        && authorization.regionMatches(
                                        true,
                                        0,
                                        "Bearer ",
                                        0,
                                        7
                                );
                            }
                    ));
        }

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.frontend-origin}") String frontendOrigin
    ) {
        var config = new CorsConfiguration();

        config.setAllowedOrigins(List.of(
                frontendOrigin,
                "http://localhost:8081"
        ));

        config.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PATCH",
                "DELETE",
                "OPTIONS"
        ));

        config.setAllowedHeaders(List.of(
                "Content-Type",
                "Authorization",
                "X-XSRF-TOKEN"
        ));

        config.setAllowCredentials(true);

        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);

        return source;
    }
}