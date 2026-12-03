package com.example.studybudybackend.backend.security;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

class SecurityConfigTests {

    @Test
    void allowsBrowserMutationMethodsUsedByTheFrontend() {
        CorsConfigurationSourceTestAdapter source = new CorsConfigurationSourceTestAdapter(
                new SecurityConfig().corsConfigurationSource("http://localhost:8081")
        );

        CorsConfiguration configuration = source.forRequest("/api/auth/me/display-name");

        assertTrue(configuration.getAllowedMethods().containsAll(List.of("PATCH", "DELETE")));
    }

    private record CorsConfigurationSourceTestAdapter(
            org.springframework.web.cors.CorsConfigurationSource source
    ) {
        CorsConfiguration forRequest(String path) {
            MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", path);
            request.addHeader("Origin", "http://localhost:8081");
            return source.getCorsConfiguration(request);
        }
    }
}
