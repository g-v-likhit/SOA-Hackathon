package com.healthconnect.patient;

public record PatientResponse(
        Long patientId,
        String name,
        String email,
        String medicalHistorySummary) {

    public static PatientResponse from(Patient patient) {
        return new PatientResponse(
                patient.getPatientId(),
                patient.getName(),
                patient.getEmail(),
                patient.getMedicalHistorySummary());
    }
}
