package com.healthconnect.gateway;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "security.jwt.issuer=healthconnect-auth",
        "logging.level.WireMock=OFF",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=true",
        "spring.cloud.discovery.client.simple.instances.PRACTITIONER-SERVICE[0].uri=http://localhost:${wiremock.server.port}",
        "spring.cloud.service-registry.auto-registration.enabled=false"
})
@AutoConfigureWebTestClient
@AutoConfigureWireMock(port = 0)
class GatewayPractitionerContractTest {

    private static final byte[] SIGNING_KEY =
            Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");

    @Autowired
    private WebTestClient webTestClient;

    @BeforeEach
    void stubPractitionerSearchContract() {
        stubFor(get(urlPathEqualTo("/api/practitioners"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withHeader("X-Contract-Instance", "practitioner-stub")
                        .withBody("""
                                [{
                                  "practitionerId": 91001,
                                  "name": "Dr. Contract Example",
                                  "specialization": "General Practice",
                                  "consultationFee": 75.00,
                                  "availabilityStatus": "AVAILABLE"
                                }]
                                """)));
    }

    @Test
    void gatewayForwardsThePractitionerSearchConsumerContractToDiscoveredService() throws Exception {
        webTestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/practitioners")
                        .queryParam("specialization", "General Practice")
                        .build())
                .header("Authorization", "Bearer " + patientToken())
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Contract-Instance", "practitioner-stub")
                .expectBody()
                .jsonPath("$[0].practitionerId").isEqualTo(91001)
                .jsonPath("$[0].specialization").isEqualTo("General Practice");

        verify(1, getRequestedFor(urlPathEqualTo("/api/practitioners")));
    }

    private String patientToken() throws Exception {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(300);
        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64Url(String.format(
                "{\"iss\":\"healthconnect-auth\",\"sub\":\"contract-patient@example.test\","
                        + "\"userId\":91002,\"roles\":[\"PATIENT\"],\"iat\":%d,\"exp\":%d}",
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
