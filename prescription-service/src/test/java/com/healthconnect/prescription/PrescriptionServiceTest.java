package com.healthconnect.prescription;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class PrescriptionServiceTest {

    @Mock
    private PrescriptionRepository prescriptionRepository;

    @Mock
    private AppointmentConsultationValidator appointmentValidator;

    @InjectMocks
    private PrescriptionService prescriptionService;

    @Test
    void createRequiresACompletedAppointment() {
        when(prescriptionRepository.saveAndFlush(org.mockito.ArgumentMatchers.any(Prescription.class)))
                .thenAnswer(invocation -> {
                    Prescription prescription = invocation.getArgument(0);
                    prescription.setPrescriptionId(5L);
                    return prescription;
                });

        PrescriptionResponse response = prescriptionService.create(
                new PrescriptionRequest(21L, "Synthetic medication 10 mg", "Take once daily"),
                null);

        assertEquals(5L, response.prescriptionId());
        verify(appointmentValidator).requireCompletedAppointment(21L, null);
    }

    @Test
    void deleteVoidsTheRecordInsteadOfRemovingIt() {
        Prescription prescription = new Prescription();
        prescription.setPrescriptionId(8L);
        prescription.setAppointmentId(41L);
        when(prescriptionRepository.findById(8L)).thenReturn(Optional.of(prescription));

        prescriptionService.delete(8L, null);

        assertNotNull(prescription.getVoidedAt());
        verify(prescriptionRepository).saveAndFlush(prescription);
        verify(prescriptionRepository, never()).delete(prescription);
        verify(appointmentValidator).requireAccessibleAppointment(41L, null);
    }

    @Test
    void missingPrescriptionReturnsNotFound() {
        when(prescriptionRepository.findById(404L)).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class, () -> prescriptionService.findById(404L, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
    }
}
