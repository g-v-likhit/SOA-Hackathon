package com.healthconnect.patient;

import java.time.Instant;

public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
