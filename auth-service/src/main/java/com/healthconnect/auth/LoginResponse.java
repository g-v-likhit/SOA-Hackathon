package com.healthconnect.auth;

public record LoginResponse(String token, String tokenType, long expiresIn) {
}
