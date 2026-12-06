package de.kugi.dev.battleoftheuniverse.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import de.kugi.dev.battleoftheuniverse.user.dto.InviteLinkView;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
    @Mock
    private InviteService inviteService;

    private AccountBootstrap bootstrap(boolean registrationClosed, BootstrapAccountsProperties.Account... accounts) {
        return new AccountBootstrap(userRepository, userService, appSettingsService, inviteService,
                new BootstrapAccountsProperties(List.of(accounts), registrationClosed, null), "https://beta.example.org/");
    }

    private static BootstrapAccountsProperties.Account account(String username, String email, String password, Role role) {
        return new BootstrapAccountsProperties.Account(username, email, password, role);
    }

    @Test
    void doesNothingWhenNothingIsConfigured() {
        new AccountBootstrap(userRepository, userService, appSettingsService, inviteService,
                new BootstrapAccountsProperties(null, false, null), "").run(null);

        verifyNoInteractions(userRepository, userService, appSettingsService, inviteService);
    }

    @Test
    void accountWithoutPasswordGetsAnUnusableRandomPasswordAndAnInviteLink() {
        when(userService.createAccount(eq("deadlysilence"), eq("ds@example.org"), any(), eq(Role.PLAYER), isNull()))
                .thenReturn(new UserView(7L, "deadlysilence", "ds@example.org", Role.PLAYER, "en"));
        when(inviteService.issue(7L)).thenReturn(new InviteLinkView("tok", Instant.parse("2026-12-07T12:00:00Z")));

        bootstrap(false, account("deadlysilence", "ds@example.org", null, null)).run(null);

        ArgumentCaptor<String> password = ArgumentCaptor.forClass(String.class);
        verify(userService).createAccount(eq("deadlysilence"), eq("ds@example.org"), password.capture(), eq(Role.PLAYER), isNull());
        assertThat(password.getValue()).hasSizeGreaterThanOrEqualTo(40);
        verify(inviteService).issue(7L);
    }

    @Test
    void inviteOnStartupReissuesLinksForExistingAccounts() {
        User bloody = new User("Bloody", "b@example.org", "hash");
        bloody.setId(3L);
        when(userRepository.findByUsername("Bloody")).thenReturn(Optional.of(bloody));
        when(inviteService.issue(3L)).thenReturn(new InviteLinkView("tok", Instant.now()));

        new AccountBootstrap(userRepository, userService, appSettingsService, inviteService,
                new BootstrapAccountsProperties(null, false, List.of(" Bloody ", "")), "").run(null);

        verify(inviteService).issue(3L);
    }

    @Test
    void inviteOnStartupFailsForUnknownAccounts() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        AccountBootstrap bootstrap = new AccountBootstrap(userRepository, userService, appSettingsService, inviteService,
                new BootstrapAccountsProperties(null, false, List.of("ghost")), "");

        assertThatThrownBy(() -> bootstrap.run(null)).isInstanceOf(IllegalStateException.class).hasMessageContaining("ghost");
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
        assertThatThrownBy(() -> bootstrap(false, account("Bloody", " ", null, Role.ADMIN)).run(null))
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
