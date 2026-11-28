package com.healthconnect.security;

import java.io.IOException;
import java.time.Instant;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

public class SecurityErrorHandler {

    private final ObjectMapper objectMapper;

    public SecurityErrorHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, exception) ->
                writeError(request, response, HttpStatus.UNAUTHORIZED, "Authentication is required");
    }

    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, exception) ->
                writeError(request, response, HttpStatus.FORBIDDEN, "The authenticated user is not authorized");
    }

    private void writeError(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                new SecurityError(Instant.now(), status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }

    public record SecurityError(Instant timestamp, int status, String error, String message, String path) {
    }
}
