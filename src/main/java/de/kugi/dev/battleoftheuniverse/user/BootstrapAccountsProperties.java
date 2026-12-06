package de.kugi.dev.battleoftheuniverse.user;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Accounts to create on startup and whether self-registration is closed ({@code game.bootstrap.*}),
 * see {@link AccountBootstrap}. From the environment, list entries bind by index, e.g.
 * {@code GAME_BOOTSTRAP_ACCOUNTS_0_USERNAME}, {@code GAME_BOOTSTRAP_ACCOUNTS_0_ROLE=ADMIN}.
 */
@ConfigurationProperties(prefix = "game.bootstrap")
public record BootstrapAccountsProperties(@Nullable List<Account> accounts, boolean registrationClosed) {

    public List<Account> accountsOrEmpty() {
        return accounts == null ? List.of() : accounts;
    }

    /** {@code role} defaults to {@link Role#PLAYER}. */
    public record Account(@Nullable String username, @Nullable String email, @Nullable String password, @Nullable Role role) {
    }
}
