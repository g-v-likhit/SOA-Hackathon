package com.healthconnect.prescription;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:prescriptiontest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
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
class PrescriptionApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PrescriptionRepository prescriptionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AppointmentConsultationValidator appointmentValidator;

    @BeforeEach
    void clearTestDatabaseAndConfigureExternalChecks() {
        prescriptionRepository.deleteAll();
        doNothing().when(appointmentValidator).requireCompletedAppointment(anyLong(), nullable(String.class));
        doNothing().when(appointmentValidator).requireAccessibleAppointment(anyLong(), nullable(String.class));
    }

    @Test
    void prescriptionCrudRetainsVoidedRecords() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prescriptionJson(41L, "Synthetic medication", "Take daily")))
                .andExpect(status().isCreated())
                .andReturn();
        long prescriptionId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("prescriptionId").asLong();

        mockMvc.perform(get("/api/prescriptions/{prescriptionId}", prescriptionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointmentId").value(41));
        mockMvc.perform(get("/api/prescriptions").param("appointmentId", "41"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].prescriptionId").value(prescriptionId));

        mockMvc.perform(put("/api/prescriptions/{prescriptionId}", prescriptionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prescriptionJson(41L, "Synthetic medication", "Updated instruction")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instructions").value("Updated instruction"));

        mockMvc.perform(delete("/api/prescriptions/{prescriptionId}", prescriptionId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/prescriptions/{prescriptionId}", prescriptionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voidedAt").isNotEmpty());
        mockMvc.perform(put("/api/prescriptions/{prescriptionId}", prescriptionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prescriptionJson(41L, "Synthetic medication", "Attempted rewrite")))
                .andExpect(status().isConflict());
        org.junit.jupiter.api.Assertions.assertEquals(1, prescriptionRepository.count());
    }

    @Test
    void prescriptionRequiresCompletedAppointmentAndValidInput() throws Exception {
        doThrow(new ApiException(HttpStatus.CONFLICT, "Appointment is not completed"))
                .when(appointmentValidator).requireCompletedAppointment(99L, null);

        mockMvc.perform(post("/api/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prescriptionJson(99L, "Synthetic medication", "Take daily")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appointmentId\":0,\"medicationDetails\":\"\",\"instructions\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithAnonymousUser
    void prescriptionEndpointsRejectMissingAuthentication() throws Exception {
        mockMvc.perform(get("/api/prescriptions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @org.springframework.security.test.context.support.WithMockUser(roles = "PATIENT")
    void patientsCannotIssuePrescriptionsOrReadAnInaccessibleAppointment() throws Exception {
        Prescription prescription = new Prescription();
        prescription.setAppointmentId(41L);
        prescription.setMedicationDetails("Synthetic medication");
        prescription.setInstructions("Take daily");
        long prescriptionId = prescriptionRepository.saveAndFlush(prescription).getPrescriptionId();
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "The caller cannot access that appointment"))
                .when(appointmentValidator).requireAccessibleAppointment(41L, null);

        mockMvc.perform(post("/api/prescriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prescriptionJson(41L, "Synthetic medication", "Take daily")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/prescriptions/{prescriptionId}", prescriptionId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    private String prescriptionJson(Long appointmentId, String medicationDetails, String instructions)
            throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of(
                "appointmentId", appointmentId,
                "medicationDetails", medicationDetails,
                "instructions", instructions));
    }
}
