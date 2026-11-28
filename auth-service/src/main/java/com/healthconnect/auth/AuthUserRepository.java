package com.healthconnect.auth;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthUserRepository extends JpaRepository<AuthUser, Long> {

    boolean existsByEmail(String email);

    Optional<AuthUser> findByEmail(String email);
}
