package com.healthconnect.auth;

import com.healthconnect.security.Role;
import jakarta.validation.constraints.NotNull;

public record AdminRoleRequest(@NotNull Role role) {
}
