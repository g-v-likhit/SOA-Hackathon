package com.healthconnect.patient;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:patienttest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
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
@WithMockUser(roles = "ADMIN")
class PatientApiIntegrationTest {

    private static final String TEST_JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PatientRepository patientRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearTestDatabase() {
        patientRepository.deleteAll();
    }

    @Test
    void patientCanBeCreatedReadUpdatedAndDeletedWithoutExposingPassword() throws Exception {
        String createJson = """
                {
                  "name": "Synthetic Patient",
                  "email": "synthetic@example.test",
                  "password": "StrongPass-2026!",
                  "medicalHistorySummary": "Synthetic test data"
                }
                """;

        MvcResult created = mockMvc.perform(post("/api/patients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();
        long patientId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("patientId").asLong();

        mockMvc.perform(get("/api/patients/{patientId}", patientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("synthetic@example.test"))
                .andExpect(jsonPath("$.password").doesNotExist());

        String updateJson = """
                {
                  "name": "Updated Synthetic Patient",
                  "email": "SYNTHETIC@example.test",
                  "password": "UpdatedPass-2026!",
                  "medicalHistorySummary": "Updated synthetic test data"
                }
                """;
        mockMvc.perform(put("/api/patients/{patientId}", patientId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Synthetic Patient"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(delete("/api/patients/{patientId}", patientId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/patients/{patientId}", patientId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void duplicateEmailAndInvalidInputReturnStandardErrors() throws Exception {
        String valid = """
                {
                  "name": "Synthetic Patient",
                  "email": "duplicate@example.test",
                  "password": "StrongPass-2026!",
                  "medicalHistorySummary": "Synthetic test data"
                }
                """;
        mockMvc.perform(post("/api/patients").contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isCreated());

        String duplicate = valid.replace("duplicate@example.test", "DUPLICATE@example.test");
        mockMvc.perform(post("/api/patients").contentType(MediaType.APPLICATION_JSON).content(duplicate))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/patients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithAnonymousUser
    void protectedPatientEndpointsRejectMissingAuthentication() throws Exception {
        mockMvc.perform(get("/api/patients"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "caller@example.test", roles = "PATIENT")
    void patientCannotReadAnotherPatientsProfile() throws Exception {
        Patient otherPatient = new Patient();
        otherPatient.setName("Synthetic Other Patient");
        otherPatient.setEmail("other@example.test");
        otherPatient.setPassword("not-returned");
        otherPatient.setMedicalHistorySummary("Synthetic test data");
        long otherPatientId = patientRepository.saveAndFlush(otherPatient).getPatientId();

        mockMvc.perform(get("/api/patients/{patientId}", otherPatientId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithAnonymousUser
    void protectedPatientEndpointsRejectExpiredSignedTokens() throws Exception {
        mockMvc.perform(get("/api/patients/me").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized());
    }

    private String expiredToken() throws Exception {
        long expiredAt = Instant.now().minusSeconds(60).getEpochSecond();
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payloadJson = "{\"iss\":\"healthconnect-auth\",\"sub\":\"expired@example.test\","
                + "\"userId\":1,\"roles\":[\"PATIENT\"],\"iat\":" + (expiredAt - 60)
                + ",\"exp\":" + expiredAt + "}";
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String unsignedToken = header + "." + payload;
        Mac signer = Mac.getInstance("HmacSHA256");
        signer.init(new SecretKeySpec(Base64.getDecoder().decode(TEST_JWT_SECRET), "HmacSHA256"));
        String signature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(signer.doFinal(unsignedToken.getBytes(StandardCharsets.US_ASCII)));
        return unsignedToken + "." + signature;
    }
}
