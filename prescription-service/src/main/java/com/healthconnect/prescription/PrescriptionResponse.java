package com.healthconnect.prescription;

import java.time.LocalDate;
import java.time.Instant;

public record PrescriptionResponse(
        Long prescriptionId,
        Long appointmentId,
        String medicationDetails,
        String instructions,
        LocalDate issuedDate,
        Instant voidedAt) {

    public static PrescriptionResponse from(Prescription prescription) {
        return new PrescriptionResponse(
                prescription.getPrescriptionId(),
                prescription.getAppointmentId(),
                prescription.getMedicationDetails(),
                prescription.getInstructions(),
                prescription.getIssuedDate(),
                prescription.getVoidedAt());
    }
}
