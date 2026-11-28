package com.healthconnect.appointment;

import java.time.Instant;
import java.time.LocalDateTime;

public record AppointmentResponse(
        Long appointmentId,
        Long patientId,
        Long practitionerId,
        LocalDateTime appointmentTime,
        AppointmentStatus appointmentStatus,
        Instant createdAt) {

    public static AppointmentResponse from(Appointment appointment) {
        return new AppointmentResponse(
                appointment.getAppointmentId(),
                appointment.getPatientId(),
                appointment.getPractitionerId(),
                appointment.getAppointmentTime(),
                appointment.getAppointmentStatus(),
                appointment.getCreatedAt());
    }
}
