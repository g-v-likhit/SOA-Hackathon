package com.healthconnect.prescription;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PrescriptionRequest(
        @NotNull @Positive Long appointmentId,
        @NotBlank @Size(max = 4000) String medicationDetails,
        @NotBlank @Size(max = 4000) String instructions) {
}
