package com.solarvision.backend.bootstrap;

import com.solarvision.backend.organization.Organization;
import com.solarvision.backend.organization.OrganizationRepository;
import com.solarvision.backend.user.Role;
import com.solarvision.backend.user.RoleRepository;
import com.solarvision.backend.user.User;
import com.solarvision.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FirstAdminInitializerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private FirstAdminInitializer initializer(String email, String password) {
        return new FirstAdminInitializer(userRepository, roleRepository, organizationRepository, passwordEncoder,
            email, password, "Shashini", "Admin", "SolarVision Energy");
    }

    @Test
    void doesNothing_whenNoAdminEmailIsConfigured() {
        initializer("", "").run(null);

        verifyNoInteractions(userRepository, roleRepository, organizationRepository, passwordEncoder);
    }

    @Test
    void doesNothing_whenAnAdministratorAlreadyExists() {
        when(userRepository.existsByRoles_Name("ADMIN")).thenReturn(true);

        initializer("admin@company.lk", "a-strong-password").run(null);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void createsTheFirstAdmin_inTheExistingCompany_withATemporaryPassword() {
        Role adminRole = new Role(1L, "ADMIN", "Administrator");
        Organization company = new Organization();
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(adminRole));
        when(organizationRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(company));
        when(passwordEncoder.encode("a-strong-password")).thenReturn("hashed");

        initializer("  Admin@Company.LK ", "a-strong-password").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User admin = saved.getValue();
        assertThat(admin.getEmail()).isEqualTo("admin@company.lk");
        assertThat(admin.getPasswordHash()).isEqualTo("hashed");
        assertThat(admin.isMustChangePassword()).isTrue();
        assertThat(admin.getRoles()).containsExactly(adminRole);
        assertThat(admin.getOrganization()).isSameAs(company);
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void refusesAPasswordShorterThan12Characters() {
        assertThatThrownBy(() -> initializer("admin@company.lk", "short").run(null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("at least 12");
        verify(userRepository, never()).save(any());
    }

    @Test
    void refusesAnEmailThatBelongsToAnExistingNonAdminUser() {
        when(userRepository.existsByEmail("demo.manager@example.com")).thenReturn(true);

        assertThatThrownBy(() -> initializer("demo.manager@example.com", "a-strong-password").run(null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("already belongs");
        verify(userRepository, never()).save(any());
    }
}
