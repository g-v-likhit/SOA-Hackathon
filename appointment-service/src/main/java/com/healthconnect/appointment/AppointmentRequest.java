package com.healthconnect.appointment;

import java.time.LocalDateTime;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AppointmentRequest(
        @NotNull @Positive Long patientId,
        @NotNull @Positive Long practitionerId,
        @NotNull @Future LocalDateTime appointmentTime,
        AppointmentStatus appointmentStatus) {
}
