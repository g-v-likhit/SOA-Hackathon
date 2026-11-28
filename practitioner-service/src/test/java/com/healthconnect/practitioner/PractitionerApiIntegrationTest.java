package com.healthconnect.practitioner;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.test.context.support.WithMockUser;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:practitionertest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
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
class PractitionerApiIntegrationTest {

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
    void practitionerCrudSearchAndAvailabilityEndpointsWork() throws Exception {
        String createJson = """
                {
                  "name": "Dr. Synthetic",
                  "specialization": "Family Medicine",
                  "consultationFee": 125.00,
                  "availabilityStatus": "AVAILABLE",
                  "authUserId": 7001
                }
                """;
        MvcResult created = mockMvc.perform(post("/api/practitioners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();
        long practitionerId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("practitionerId").asLong();

        mockMvc.perform(get("/api/practitioners")
                        .param("specialization", "family medicine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].practitionerId").value(practitionerId));

        mockMvc.perform(patch("/api/practitioners/{practitionerId}/availability", practitionerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"UNAVAILABLE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityStatus").value("UNAVAILABLE"));

        String updateJson = """
                {
                  "name": "Dr. Updated Synthetic",
                  "specialization": "Primary Care",
                  "consultationFee": 150.00,
                  "availabilityStatus": "AVAILABLE",
                  "authUserId": 7001
                }
                """;
        mockMvc.perform(put("/api/practitioners/{practitionerId}", practitionerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialization").value("Primary Care"));

        mockMvc.perform(delete("/api/practitioners/{practitionerId}", practitionerId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/practitioners/{practitionerId}", practitionerId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidPractitionerInputReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/practitioners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "specialization": "",
                                  "consultationFee": -1,
                                  "availabilityStatus": "ON_CALL"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "PATIENT")
    void patientsCannotCreatePractitionerProfiles() throws Exception {
        mockMvc.perform(post("/api/practitioners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dr. Unauthorized",
                                  "specialization": "Family Medicine",
                                  "consultationFee": 100.00,
                                  "availabilityStatus": "AVAILABLE",
                                  "authUserId": 9001
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
