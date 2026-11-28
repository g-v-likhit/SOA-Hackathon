package com.healthconnect.auth;

import java.io.IOException;
import java.util.List;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.healthconnect.security.Role;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile("!local-demo-provisioning")
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final com.healthconnect.security.SecurityErrorHandler securityErrorHandler;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            com.healthconnect.security.SecurityErrorHandler securityErrorHandler) {
        this.jwtService = jwtService;
        this.securityErrorHandler = securityErrorHandler;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            try {
                JwtService.JwtIdentity identity = jwtService.validate(token);
                var authorities = identity.roles().stream()
                        .filter(role -> {
                            try {
                                Role.valueOf(role);
                                return true;
                            } catch (IllegalArgumentException exception) {
                                return false;
                            }
                        })
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();
                var authentication = new UsernamePasswordAuthenticationToken(
                        identity.subject(), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
                securityErrorHandler.authenticationEntryPoint()
                        .commence(request, response, new BadCredentialsException("Invalid or expired token"));
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
