package com.healthconnect.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import com.healthconnect.security.Role;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class LocalDemoAccountProvisionerTest {

    private static final String LOCAL_AUTH_DATABASE =
            "jdbc:postgresql://localhost:5432/healthconnect_auth";

    @Test
    void createsOnlySyntheticRolesAndStoresBcryptHashes() {
        AuthUserRepository repository = org.mockito.Mockito.mock(AuthUserRepository.class);
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        when(repository.existsByEmail(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        LocalDemoAccountProvisioner provisioner = provisioner(
                repository,
                passwordEncoder,
                true,
                "ADMIN.DEMO@example.test",
                "Synthetic-Admin-Password-2026",
                "practitioner.demo@example.test",
                "Synthetic-Practitioner-2026",
                LOCAL_AUTH_DATABASE);

        provisioner.run(null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<AuthUser>> usersCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(repository).saveAllAndFlush(usersCaptor.capture());
        List<AuthUser> users = new ArrayList<>();
        usersCaptor.getValue().forEach(users::add);
        assertThat(users).hasSize(2);
        assertThat(users).extracting(AuthUser::getEmail)
                .containsExactly("admin.demo@example.test", "practitioner.demo@example.test");
        assertThat(users).extracting(AuthUser::getRole)
                .containsExactly(Role.ADMIN, Role.PRACTITIONER);
        assertThat(passwordEncoder.matches("Synthetic-Admin-Password-2026", users.get(0).getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(
                "Synthetic-Practitioner-2026", users.get(1).getPasswordHash())).isTrue();
        assertThat(users).allSatisfy(user -> assertThat(user.getPasswordHash())
                .isNotEqualTo("Synthetic-Admin-Password-2026")
                .isNotEqualTo("Synthetic-Practitioner-2026"));
    }

    @Test
    void refusesToModifyAnExistingAccount() {
        AuthUserRepository repository = org.mockito.Mockito.mock(AuthUserRepository.class);
        when(repository.existsByEmail("admin.demo@example.test")).thenReturn(true);
        LocalDemoAccountProvisioner provisioner = provisioner(
                repository,
                new BCryptPasswordEncoder(),
                true,
                "admin.demo@example.test",
                "Synthetic-Admin-Password-2026",
                "practitioner.demo@example.test",
                "Synthetic-Practitioner-2026",
                LOCAL_AUTH_DATABASE);

        assertThatThrownBy(() -> provisioner.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("will not modify existing accounts");
        verify(repository, never()).saveAllAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void refusesProvisioningOutsideLocalAuthDatabaseOrWithoutExplicitEnablement() {
        AuthUserRepository repository = org.mockito.Mockito.mock(AuthUserRepository.class);
        LocalDemoAccountProvisioner remote = provisioner(
                repository,
                new BCryptPasswordEncoder(),
                true,
                "admin.demo@example.test",
                "Synthetic-Admin-Password-2026",
                "practitioner.demo@example.test",
                "Synthetic-Practitioner-2026",
                "jdbc:postgresql://db.example.test:5432/healthconnect_auth");
        assertThatThrownBy(() -> remote.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("restricted to localhost");

        LocalDemoAccountProvisioner disabled = provisioner(
                repository,
                new BCryptPasswordEncoder(),
                false,
                "admin.demo@example.test",
                "Synthetic-Admin-Password-2026",
                "practitioner.demo@example.test",
                "Synthetic-Practitioner-2026",
                LOCAL_AUTH_DATABASE);
        assertThatThrownBy(() -> disabled.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HC_DEMO_PROVISIONING_ENABLED=true");
        verify(repository, never()).saveAllAndFlush(org.mockito.ArgumentMatchers.any());
    }

    private LocalDemoAccountProvisioner provisioner(
            AuthUserRepository repository,
            BCryptPasswordEncoder passwordEncoder,
            boolean enabled,
            String adminEmail,
            String adminPassword,
            String practitionerEmail,
            String practitionerPassword,
            String datasourceUrl) {
        return new LocalDemoAccountProvisioner(
                repository,
                passwordEncoder,
                enabled,
                adminEmail,
                adminPassword,
                practitionerEmail,
                practitionerPassword,
                datasourceUrl);
    }
}
