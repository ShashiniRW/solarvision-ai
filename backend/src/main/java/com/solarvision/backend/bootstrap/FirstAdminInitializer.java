package com.solarvision.backend.bootstrap;

import com.solarvision.backend.organization.Organization;
import com.solarvision.backend.organization.OrganizationRepository;
import com.solarvision.backend.user.Role;
import com.solarvision.backend.user.RoleRepository;
import com.solarvision.backend.user.User;
import com.solarvision.backend.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Creates the very first administrator from server settings (ADMIN_EMAIL / ADMIN_PASSWORD),
 * but only when no administrator exists yet. Safe to run on every start.
 * The password is temporary: the admin must choose a new one at the first sign-in.
 */
@Slf4j
@Component
@Order(2) // after the demo data (@Order(1)), so on a demo server the admin joins the demo company
public class FirstAdminInitializer implements ApplicationRunner {

    static final String ADMIN_ROLE = "ADMIN";
    static final int MIN_PASSWORD_LENGTH = 12;
    static final int MAX_PASSWORD_BYTES = 72; // BCrypt only uses the first 72 bytes

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String firstName;
    private final String lastName;
    private final String organizationName;

    public FirstAdminInitializer(UserRepository userRepository,
                                 RoleRepository roleRepository,
                                 OrganizationRepository organizationRepository,
                                 PasswordEncoder passwordEncoder,
                                 @Value("${app.bootstrap.admin-email:}") String email,
                                 @Value("${app.bootstrap.admin-password:}") String password,
                                 @Value("${app.bootstrap.admin-first-name:System}") String firstName,
                                 @Value("${app.bootstrap.admin-last-name:Administrator}") String lastName,
                                 @Value("${app.bootstrap.organization-name:SolarVision Energy}") String organizationName) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
        this.firstName = firstName;
        this.lastName = lastName;
        this.organizationName = organizationName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank()) {
            log.info("First admin: ADMIN_EMAIL is not set - skipped");
            return;
        }
        if (userRepository.existsByRoles_Name(ADMIN_ROLE)) {
            log.info("First admin: an administrator already exists - nothing to do");
            return;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        validate(normalizedEmail);

        Role adminRole = roleRepository.findByName(ADMIN_ROLE)
            .orElseThrow(() -> new IllegalStateException("First admin: role ADMIN is missing in the database"));
        Organization organization = organizationRepository.findFirstByOrderByIdAsc()
            .orElseGet(this::createOrganization);

        User admin = new User();
        admin.setOrganization(organization);
        admin.setFirstName(firstName.trim());
        admin.setLastName(lastName.trim());
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setMustChangePassword(true); // the server password is only for the first sign-in
        admin.getRoles().add(adminRole);
        userRepository.save(admin);

        log.info("First admin: created {} (must choose a new password at the first sign-in)", normalizedEmail);
    }

    private void validate(String normalizedEmail) {
        if (!EMAIL.matcher(normalizedEmail).matches()) {
            throw new IllegalStateException("First admin: ADMIN_EMAIL is not a valid email address");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                "First admin: ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalStateException(
                "First admin: ADMIN_PASSWORD must be at most " + MAX_PASSWORD_BYTES + " bytes");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalStateException(
                "First admin: ADMIN_EMAIL already belongs to a user who is not an administrator - use another email");
        }
    }

    private Organization createOrganization() {
        Organization organization = new Organization();
        organization.setName(organizationName.trim());
        return organizationRepository.save(organization);
    }
}
