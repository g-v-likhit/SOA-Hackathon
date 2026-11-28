package com.healthconnect.practitioner;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PractitionerRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String specialization,
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal consultationFee,
        @NotBlank @Pattern(regexp = "AVAILABLE|UNAVAILABLE") String availabilityStatus,
        @Positive Long authUserId) {
}
