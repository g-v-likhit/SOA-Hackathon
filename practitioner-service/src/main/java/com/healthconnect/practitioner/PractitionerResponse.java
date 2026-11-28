package com.healthconnect.practitioner;

import java.math.BigDecimal;

public record PractitionerResponse(
        Long practitionerId,
        String name,
        String specialization,
        BigDecimal consultationFee,
        String availabilityStatus) {

    public static PractitionerResponse from(Practitioner practitioner) {
        return new PractitionerResponse(
                practitioner.getPractitionerId(),
                practitioner.getName(),
                practitioner.getSpecialization(),
                practitioner.getConsultationFee(),
                practitioner.getAvailabilityStatus());
    }
}
