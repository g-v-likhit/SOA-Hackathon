package com.healthconnect.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "security.jwt.issuer=healthconnect-auth",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false"
})
@AutoConfigureWebTestClient
class GatewaySecurityIntegrationTest {

    private static final byte[] SIGNING_KEY =
            Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    @Test
    void protectedRoutesRejectMissingJwtAndRoleChecksDenyPatientsFromAdminPaths() {
        webTestClient.get()
                .uri("/api/patients/me")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.path").isEqualTo("/api/patients/me");

        webTestClient.mutateWith(mockJwt().authorities(() -> "ROLE_PATIENT"))
                .get()
                .uri("/auth/admin/users")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.status").isEqualTo(403)
                .jsonPath("$.path").isEqualTo("/auth/admin/users");
    }

    @Test
    void gatewayRejectsMalformedExpiredAndTamperedJwtTokens() throws Exception {
        String expired = token(Instant.now().minusSeconds(60));
        String[] parts = token(Instant.now().plusSeconds(300)).split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        String tampered = String.join(".", parts);

        for (String invalidToken : new String[] { "not-a-jwt", expired, tampered }) {
            webTestClient.get()
                    .uri("/api/practitioners")
                    .header("Authorization", "Bearer " + invalidToken)
                    .exchange()
                    .expectStatus().isUnauthorized();
        }
    }

    @Test
    void discoveryRoutesUseLogicalServiceNames() {
        Map<String, String> routes = routeDefinitionLocator.getRouteDefinitions()
                .collectList()
                .block()
                .stream()
                .collect(Collectors.toMap(RouteDefinition::getId, route -> route.getUri().toString()));

        assertThat(routes)
                .containsEntry("auth-service", "lb://AUTH-SERVICE")
                .containsEntry("patient-service", "lb://PATIENT-SERVICE")
                .containsEntry("practitioner-service", "lb://PRACTITIONER-SERVICE")
                .containsEntry("appointment-service", "lb://APPOINTMENT-SERVICE")
                .containsEntry("prescription-service", "lb://PRESCRIPTION-SERVICE");
    }

    private String token(Instant expiresAt) throws Exception {
        Instant issuedAt = expiresAt.isBefore(Instant.now()) ? expiresAt.minusSeconds(120) : Instant.now();
        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64Url(String.format(
                "{\"iss\":\"healthconnect-auth\",\"sub\":\"gateway-test@example.test\","
                        + "\"userId\":1234,\"roles\":[\"PATIENT\"],\"iat\":%d,\"exp\":%d}",
                issuedAt.getEpochSecond(), expiresAt.getEpochSecond()));
        String signingInput = header + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SIGNING_KEY, "HmacSHA256"));
        return signingInput + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
    }

    private String base64Url(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
