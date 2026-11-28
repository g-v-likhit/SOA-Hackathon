package com.healthconnect.appointment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private AppointmentReferenceValidator referenceValidator;

    @InjectMocks
    private AppointmentService appointmentService;

    @Test
    void scheduledAppointmentCannotTransitionDirectlyToCompleted() {
        Appointment appointment = new Appointment();
        appointment.setAppointmentId(3L);
        appointment.setAppointmentStatus(AppointmentStatus.SCHEDULED);
        when(appointmentRepository.findById(3L)).thenReturn(Optional.of(appointment));

        ApiException exception = assertThrows(ApiException.class, () -> appointmentService.updateStatus(
                3L, new AppointmentStatusRequest(AppointmentStatus.COMPLETED)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(appointmentRepository, never()).saveAndFlush(appointment);
    }
}
