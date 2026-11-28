package com.healthconnect.appointment;

public interface AppointmentReferenceValidator {

    void requirePatient(Long patientId, String authorizationHeader);

    void requirePractitioner(Long practitionerId, String authorizationHeader);

    Long getCurrentPatientId(String authorizationHeader);

    Long getCurrentPractitionerId(String authorizationHeader);
}
