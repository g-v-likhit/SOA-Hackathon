package com.healthconnect.practitioner;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PractitionerAvailabilityRequest(
        @NotBlank @Pattern(regexp = "AVAILABLE|UNAVAILABLE") String availabilityStatus) {
}
