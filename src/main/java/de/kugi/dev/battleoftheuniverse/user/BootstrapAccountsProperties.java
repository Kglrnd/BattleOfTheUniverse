package de.kugi.dev.battleoftheuniverse.user;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Accounts to create on startup, whether self-registration is closed, and accounts to (re)issue
 * an invite link for ({@code game.bootstrap.*}), see {@link AccountBootstrap}. From the environment,
 * list entries bind by index, e.g. {@code GAME_BOOTSTRAP_ACCOUNTS_0_USERNAME},
 * {@code GAME_BOOTSTRAP_ACCOUNTS_0_ROLE=ADMIN}; {@code GAME_BOOTSTRAP_INVITE_ON_STARTUP=Bloody}
 * takes a comma-separated list.
 */
@ConfigurationProperties(prefix = "game.bootstrap")
public record BootstrapAccountsProperties(@Nullable List<Account> accounts, boolean registrationClosed,
                                          @Nullable List<String> inviteOnStartup) {

    public List<Account> accountsOrEmpty() {
        return accounts == null ? List.of() : accounts;
    }

    public List<String> inviteOnStartupOrEmpty() {
        return inviteOnStartup == null ? List.of() : inviteOnStartup;
    }

    /**
     * {@code role} defaults to {@link Role#PLAYER}. Without a {@code password} the account gets an
     * unusable random one plus a one-time invite link (logged on startup) to set its own.
     */
    public record Account(@Nullable String username, @Nullable String email, @Nullable String password, @Nullable Role role) {
    }
}
