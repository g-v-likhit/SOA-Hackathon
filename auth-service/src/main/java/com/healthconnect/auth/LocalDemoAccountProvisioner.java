package com.healthconnect.auth;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.healthconnect.security.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local-demo-provisioning")
public class LocalDemoAccountProvisioner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalDemoAccountProvisioner.class);
    private static final Pattern LOCAL_AUTH_DATABASE = Pattern.compile(
            "^jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1)(?::\\d+)?/healthconnect_auth(?:\\?.*)?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEST_EMAIL = Pattern.compile(
            "^[a-z0-9][a-z0-9._%+-]*@[a-z0-9.-]+\\.test$",
            Pattern.CASE_INSENSITIVE);

    private final AuthUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String adminEmail;
    private final String adminPassword;
    private final String practitionerEmail;
    private final String practitionerPassword;
    private final String datasourceUrl;

    public LocalDemoAccountProvisioner(
            AuthUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${healthconnect.demo-provisioning.enabled:false}") boolean enabled,
            @Value("${healthconnect.demo-provisioning.admin-email:}") String adminEmail,
            @Value("${healthconnect.demo-provisioning.admin-password:}") String adminPassword,
            @Value("${healthconnect.demo-provisioning.practitioner-email:}") String practitionerEmail,
            @Value("${healthconnect.demo-provisioning.practitioner-password:}") String practitionerPassword,
            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.practitionerEmail = practitionerEmail;
        this.practitionerPassword = practitionerPassword;
        this.datasourceUrl = datasourceUrl;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            throw new IllegalStateException(
                    "Local demo provisioning requires HC_DEMO_PROVISIONING_ENABLED=true.");
        }
        if (datasourceUrl == null || !LOCAL_AUTH_DATABASE.matcher(datasourceUrl).matches()) {
            throw new IllegalStateException(
                    "Local demo provisioning is restricted to localhost PostgreSQL database healthconnect_auth.");
        }

        String normalizedAdminEmail = validateAccount(adminEmail, adminPassword, "ADMIN");
        String normalizedPractitionerEmail =
                validateAccount(practitionerEmail, practitionerPassword, "PRACTITIONER");
        if (normalizedAdminEmail.equals(normalizedPractitionerEmail)) {
            throw new IllegalStateException("ADMIN and PRACTITIONER demo accounts must use distinct emails.");
        }
        if (userRepository.existsByEmail(normalizedAdminEmail)
                || userRepository.existsByEmail(normalizedPractitionerEmail)) {
            throw new IllegalStateException(
                    "A demo account email already exists. Provisioning will not modify existing accounts.");
        }

        userRepository.saveAllAndFlush(List.of(
                new AuthUser(
                        "Synthetic Review 2 Administrator",
                        normalizedAdminEmail,
                        passwordEncoder.encode(adminPassword),
                        Role.ADMIN),
                new AuthUser(
                        "Synthetic Review 2 Practitioner",
                        normalizedPractitionerEmail,
                        passwordEncoder.encode(practitionerPassword),
                        Role.PRACTITIONER)));
        LOGGER.info("Provisioned synthetic ADMIN and PRACTITIONER accounts in the local auth database.");
    }

    private String validateAccount(String email, String password, String role) {
        if (email == null || !TEST_EMAIL.matcher(email.trim()).matches()) {
            throw new IllegalStateException(role + " demo email must use the reserved .test domain.");
        }
        if (password == null) {
            throw new IllegalStateException(role + " demo password is required.");
        }
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (passwordBytes < 12 || passwordBytes > 72) {
            throw new IllegalStateException(role + " demo password must be between 12 and 72 UTF-8 bytes.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
