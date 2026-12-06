package de.kugi.dev.battleoftheuniverse.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAccountBootstrapTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminAccountBootstrap bootstrap(String username, String email, String password) {
        return new AdminAccountBootstrap(userRepository, passwordEncoder, new AdminAccountProperties(username, email, password));
    }

    @Test
    void doesNothingWithoutUsername() {
        bootstrap(null, null, null).run(null);
        bootstrap("  ", "a@b.de", "long-enough-password").run(null);

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void createsAdminWhenMissing() {
        when(userRepository.existsByUsername("root")).thenReturn(false);
        when(passwordEncoder.encode("long-enough-password")).thenReturn("hash");

        bootstrap("root", "root@example.org", "long-enough-password").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("root");
        assertThat(saved.getValue().getEmail()).isEqualTo("root@example.org");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hash");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void leavesExistingAccountUntouched() {
        when(userRepository.existsByUsername("root")).thenReturn(true);

        bootstrap("root", "root@example.org", "long-enough-password").run(null);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsShortPassword() {
        when(userRepository.existsByUsername("root")).thenReturn(false);

        assertThatThrownBy(() -> bootstrap("root", "root@example.org", "short").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_PASSWORD");
        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsMissingEmail() {
        when(userRepository.existsByUsername("root")).thenReturn(false);

        assertThatThrownBy(() -> bootstrap("root", " ", "long-enough-password").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_EMAIL");
    }
}
