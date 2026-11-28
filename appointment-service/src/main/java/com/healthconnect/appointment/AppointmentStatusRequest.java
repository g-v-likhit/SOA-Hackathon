package com.healthconnect.appointment;

import jakarta.validation.constraints.NotNull;

public record AppointmentStatusRequest(@NotNull AppointmentStatus appointmentStatus) {
}
