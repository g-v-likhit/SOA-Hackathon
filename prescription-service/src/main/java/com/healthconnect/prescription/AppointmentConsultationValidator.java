package com.healthconnect.prescription;

public interface AppointmentConsultationValidator {

    void requireCompletedAppointment(Long appointmentId, String authorizationHeader);

    void requireAccessibleAppointment(Long appointmentId, String authorizationHeader);
}
