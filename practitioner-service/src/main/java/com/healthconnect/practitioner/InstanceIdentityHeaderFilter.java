package com.healthconnect.practitioner;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class InstanceIdentityHeaderFilter extends OncePerRequestFilter {

    private final String instanceId;

    public InstanceIdentityHeaderFilter(
            @Value("${spring.application.name:practitioner-service}") String serviceName,
            @Value("${server.port:8083}") int port) {
        this.instanceId = serviceName + ":" + port;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        response.setHeader("X-HealthConnect-Instance", instanceId);
        filterChain.doFilter(request, response);
    }
}
