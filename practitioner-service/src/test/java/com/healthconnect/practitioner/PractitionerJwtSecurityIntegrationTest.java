package com.healthconnect.practitioner;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practitionerjwt;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "security.jwt.issuer=healthconnect-auth",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false"
})
@AutoConfigureMockMvc
class PractitionerJwtSecurityIntegrationTest {

    private static final byte[] SIGNING_KEY =
            Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PractitionerRepository practitionerRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearTestDatabase() {
        practitionerRepository.deleteAll();
    }

    @Test
    void missingMalformedExpiredAndTamperedTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/practitioners"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/practitioners").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/practitioners")
                        .header("Authorization", "Bearer " + token("PATIENT", 1001L, Instant.now().minusSeconds(60))))
                .andExpect(status().isUnauthorized());

        String[] parts = token("PATIENT", 1001L, Instant.now().plusSeconds(300)).split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        mockMvc.perform(get("/api/practitioners")
                        .header("Authorization", "Bearer " + String.join(".", parts)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validJwtIsAcceptedButPatientCannotCreatePractitioner() throws Exception {
        String patientToken = token("PATIENT", 1002L, Instant.now().plusSeconds(300));
        mockMvc.perform(get("/api/practitioners")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-HealthConnect-Instance", "practitioner-service:8083"));

        mockMvc.perform(post("/api/practitioners")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dr. Unauthorized",
                                  "specialization": "Family Medicine",
                                  "consultationFee": 100.00,
                                  "availabilityStatus": "AVAILABLE",
                                  "authUserId": 1003
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void practitionerCannotAccessAnotherUsersProfile() throws Exception {
        Practitioner practitioner = new Practitioner();
        practitioner.setAuthUserId(2002L);
        practitioner.setName("Dr. Synthetic Owner");
        practitioner.setSpecialization("General Practice");
        practitioner.setConsultationFee(new java.math.BigDecimal("75.00"));
        practitioner.setAvailabilityStatus("AVAILABLE");
        Practitioner saved = practitionerRepository.saveAndFlush(practitioner);

        mockMvc.perform(get("/api/practitioners/{practitionerId}", saved.getPractitionerId())
                        .header("Authorization", "Bearer "
                                + token("PRACTITIONER", 2001L, Instant.now().plusSeconds(300))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void swaggerDocumentationIsPublicAndIdentifiesTheService() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("HealthConnect Practitioner Service API"))
                .andExpect(jsonPath("$.paths['/api/practitioners']").exists());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/html")));
    }

    private String token(String role, long userId, Instant expiresAt) throws Exception {
        Instant issuedAt = expiresAt.isBefore(Instant.now()) ? expiresAt.minusSeconds(120) : Instant.now();
        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64Url(objectMapper.writeValueAsString(Map.of(
                "iss", "healthconnect-auth",
                "sub", "jwt-test-" + userId + "@example.test",
                "userId", userId,
                "roles", List.of(role),
                "iat", issuedAt.getEpochSecond(),
                "exp", expiresAt.getEpochSecond())));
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
