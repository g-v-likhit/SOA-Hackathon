package com.healthconnect.auth;

public record UserResponse(Long userId, String name, String email, String role) {

    public static UserResponse from(AuthUser user) {
        return new UserResponse(user.getUserId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
