package com.apiaura.apiaura.foundation.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContextPathRoutingTest {

    @LocalServerPort
    private int port;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    @DisplayName("Controller mappings should not duplicate /api/v1 or start with double slashes")
    void controllerMappingsShouldBeRootRelativeWithoutApiV1Prefix() {
        Set<String> patterns = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream())
                .collect(java.util.stream.Collectors.toSet());

        assertThat(patterns)
                .noneMatch(p -> p.contains("/api/v1"))
                .noneMatch(p -> p.startsWith("//"))
                .contains(
                        "/auth/login",
                        "/users/me",
                        "/workspaces",
                        "/workspaces/{workspaceId}/audit-logs",
                        "/workspaces/{workspaceId}/collections",
                        "/collections/{collectionId}",
                        "/workspaces/{workspaceId}/workflows",
                        "/collections/{collectionId}/requests",
                        "/workspaces/{workspaceId}/environments",
                        "/organizations/invitations/verify"
                );
    }

    @Test
    @DisplayName("Endpoints should be served under /api/v1 context-path with SecurityConfig permitAll working")
    void endpointsShouldRespondUnderConfiguredContextPath() throws Exception {
        // Public endpoint should reach controller validation (400) rather than 401 or 404
        HttpResponse<String> loginResponse = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(loginResponse.statusCode()).isEqualTo(400);

        // Public invitation verify endpoint should reach controller (200 with valid=false) instead of 401
        HttpResponse<String> verifyResponse = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/organizations/invitations/verify?token=invalid-token"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(verifyResponse.statusCode()).isEqualTo(200);
        assertThat(verifyResponse.body()).contains("\"valid\":false");

        // Protected endpoint should require authentication (401)
        HttpResponse<String> protectedResponse = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/users/me"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(protectedResponse.statusCode()).isEqualTo(401);

        // Double /api/v1/api/v1 path should no longer exist (protected by anyRequest().authenticated() -> 401)
        HttpResponse<String> oldDoublePrefixResponse = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/api/v1/auth/login"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(oldDoublePrefixResponse.statusCode()).isEqualTo(401);

        // Actuator health should be accessible under context-path without auth (200 UP or 503 DOWN if mail/deps offline)
        HttpResponse<String> actuatorResponse = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/actuator/health"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(actuatorResponse.statusCode()).isIn(200, 503);
        assertThat(actuatorResponse.body()).contains("\"status\"");
    }
}
