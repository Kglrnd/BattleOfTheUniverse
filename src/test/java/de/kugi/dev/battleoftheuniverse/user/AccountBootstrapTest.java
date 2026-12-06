package de.kugi.dev.battleoftheuniverse.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountBootstrapTest {

    private static final String PASSWORD = "long-enough-password";

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserService userService;
    @Mock
    private AppSettingsService appSettingsService;

    private AccountBootstrap bootstrap(boolean registrationClosed, BootstrapAccountsProperties.Account... accounts) {
        return new AccountBootstrap(userRepository, userService, appSettingsService,
                new BootstrapAccountsProperties(List.of(accounts), registrationClosed));
    }

    private static BootstrapAccountsProperties.Account account(String username, String email, String password, Role role) {
        return new BootstrapAccountsProperties.Account(username, email, password, role);
    }

    @Test
    void doesNothingWhenNothingIsConfigured() {
        new AccountBootstrap(userRepository, userService, appSettingsService, new BootstrapAccountsProperties(null, false)).run(null);

        verifyNoInteractions(userRepository, userService, appSettingsService);
    }

    @Test
    void createsMissingAccountsWithTheirRoleDefaultingToPlayer() {
        bootstrap(false,
                account("Bloody", "bloody@example.org", PASSWORD, Role.ADMIN),
                account("deadlysilence", "ds@example.org", PASSWORD, null)).run(null);

        verify(userService).createAccount("Bloody", "bloody@example.org", PASSWORD, Role.ADMIN, null);
        verify(userService).createAccount("deadlysilence", "ds@example.org", PASSWORD, Role.PLAYER, null);
    }

    @Test
    void leavesExistingAccountsUntouched() {
        when(userRepository.existsByUsername("Bloody")).thenReturn(true);

        bootstrap(false, account("Bloody", "bloody@example.org", "short", Role.ADMIN)).run(null);

        verify(userService, never()).createAccount(any(), any(), any(), any(), any());
    }

    @Test
    void closesRegistrationWhenConfigured() {
        when(appSettingsService.isRegistrationEnabled()).thenReturn(true);

        bootstrap(true).run(null);

        verify(appSettingsService).setRegistrationEnabled(false);
    }

    @Test
    void leavesRegistrationAloneWhenNotConfigured() {
        bootstrap(false).run(null);

        verify(appSettingsService, never()).setRegistrationEnabled(anyBoolean());
    }

    @Test
    void rejectsShortPassword() {
        assertThatThrownBy(() -> bootstrap(false, account("Bloody", "bloody@example.org", "short", Role.ADMIN)).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Bloody").hasMessageContaining("password");
        verify(userService, never()).createAccount(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsMissingEmail() {
        assertThatThrownBy(() -> bootstrap(false, account("Bloody", " ", PASSWORD, Role.ADMIN)).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsEmailAlreadyUsedByAnotherAccount() {
        when(userRepository.existsByEmail("taken@example.org")).thenReturn(true);

        assertThatThrownBy(() -> bootstrap(false, account("Bloody", "taken@example.org", PASSWORD, Role.ADMIN)).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already used");
    }
}
