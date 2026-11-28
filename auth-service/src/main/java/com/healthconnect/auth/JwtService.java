package com.healthconnect.auth;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMillis;
    private final String issuer;

    public JwtService(
            @Value("${jwt.secret}") String base64Secret,
            @Value("${jwt.expiration-ms}") long expirationMillis,
            @Value("${jwt.issuer:healthconnect-auth}") String issuer) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.expirationMillis = expirationMillis;
        this.issuer = issuer;
    }

    public String generateToken(AuthUser user) {
        Instant issuedAt = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(user.getEmail())
                .claim("userId", user.getUserId())
                .claim("roles", List.of(user.getRole().name()))
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plusMillis(expirationMillis)))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public JwtIdentity validate(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Number userId = claims.get("userId", Number.class);
        Object rawRoles = claims.get("roles", Object.class);
        List<String> roles = rawRoles instanceof List<?> values
                ? values.stream().filter(String.class::isInstance).map(String.class::cast).toList()
                : List.of();
        if (claims.getSubject() == null || userId == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Required JWT claims are missing");
        }
        return new JwtIdentity(claims.getSubject(), userId.longValue(), roles);
    }

    public long getExpirationMillis() {
        return expirationMillis;
    }

    public record JwtIdentity(String subject, long userId, List<String> roles) {
    }
}
