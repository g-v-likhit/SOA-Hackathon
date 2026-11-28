package com.healthconnect.appointment;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:appointmenttest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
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
class AppointmentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AppointmentReferenceValidator referenceValidator;

    @BeforeEach
    void clearTestDatabase() {
        appointmentRepository.deleteAll();
        doNothing().when(referenceValidator).requirePatient(anyLong(), nullable(String.class));
        doNothing().when(referenceValidator).requirePractitioner(anyLong(), nullable(String.class));
    }

    @Test
    void appointmentCrudFiltersTransitionsAndCancellationWork() throws Exception {
        LocalDateTime slot = LocalDateTime.now().plusDays(3).withNano(0);
        String createJson = appointmentJson(12L, 24L, slot);
        MvcResult created = mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andReturn();
        long appointmentId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("appointmentId").asLong();

        mockMvc.perform(get("/api/appointments").param("patientId", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].appointmentId").value(appointmentId));
        mockMvc.perform(get("/api/appointments").param("practitionerId", "24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].appointmentId").value(appointmentId));

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(put("/api/appointments/{appointmentId}", appointmentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson(12L, 24L, slot.plusHours(1))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/appointments/{appointmentId}/status", appointmentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appointmentStatus\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointmentStatus").value("CONFIRMED"));
        mockMvc.perform(patch("/api/appointments/{appointmentId}/status", appointmentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appointmentStatus\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointmentStatus").value("COMPLETED"));
        mockMvc.perform(delete("/api/appointments/{appointmentId}", appointmentId))
                .andExpect(status().isConflict());
    }

    @Test
    void cancellationRetainsAppointmentAndReleasesItsSlot() throws Exception {
        LocalDateTime slot = LocalDateTime.now().plusDays(4).withNano(0);
        MvcResult created = mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson(16L, 28L, slot)))
                .andExpect(status().isCreated())
                .andReturn();
        long appointmentId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("appointmentId").asLong();

        mockMvc.perform(delete("/api/appointments/{appointmentId}", appointmentId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/appointments/{appointmentId}", appointmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointmentStatus").value("CANCELLED"));

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson(18L, 28L, slot)))
                .andExpect(status().isCreated());
    }

    @Test
    void concurrentRequestsCannotBookTheSamePractitionerSlot() throws Exception {
        CyclicBarrier referenceBarrier = new CyclicBarrier(2);
        doAnswer(invocation -> {
            referenceBarrier.await(10, TimeUnit.SECONDS);
            return null;
        }).when(referenceValidator).requirePractitioner(anyLong(), nullable(String.class));

        String request = appointmentJson(22L, 32L, LocalDateTime.now().plusDays(5).withNano(0));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> performCreate(request));
            Future<Integer> second = executor.submit(() -> performCreate(request));
            int firstStatus = first.get(20, TimeUnit.SECONDS);
            int secondStatus = second.get(20, TimeUnit.SECONDS);

            assertNotEquals(firstStatus, secondStatus);
            assertTrue(firstStatus == 201 || firstStatus == 409);
            assertTrue(secondStatus == 201 || secondStatus == 409);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void invalidIdsAndMissingAppointmentsReturnStandardErrors() throws Exception {
        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson(0L, 24L, LocalDateTime.now().plusDays(2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/appointments/{appointmentId}", 99999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithAnonymousUser
    void appointmentEndpointsRejectMissingAuthentication() throws Exception {
        mockMvc.perform(get("/api/appointments"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "PATIENT")
    void patientsCannotReadAnotherPatientsAppointment() throws Exception {
        Appointment appointment = new Appointment();
        appointment.setPatientId(17L);
        appointment.setPractitionerId(24L);
        appointment.setAppointmentTime(LocalDateTime.now().plusDays(3).withNano(0));
        appointment.setAppointmentStatus(AppointmentStatus.SCHEDULED);
        long appointmentId = appointmentRepository.saveAndFlush(appointment).getAppointmentId();
        org.mockito.Mockito.when(referenceValidator.getCurrentPatientId(nullable(String.class))).thenReturn(12L);

        mockMvc.perform(get("/api/appointments/{appointmentId}", appointmentId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    private int performCreate(String request) throws Exception {
        return mockMvc.perform(post("/api/appointments")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private String appointmentJson(Long patientId, Long practitionerId, LocalDateTime slot) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "patientId", patientId,
                "practitionerId", practitionerId,
                "appointmentTime", slot.toString()));
    }
}
