package de.kugi.dev.battleoftheuniverse.user;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Provisions a deployment from configuration, for setups like a closed beta where only known
 * accounts may exist and nobody can self-register:
 * <ul>
 *   <li>creates each configured account (with its role and, like any registered player, a starter
 *       planet) unless an account with that username already exists - existing accounts are never
 *       modified, so the configuration can stay in place across restarts;</li>
 *   <li>if {@code registrationClosed} is set, switches self-registration off on every startup (an
 *       admin can still reopen it at runtime, until the next restart).</li>
 * </ul>
 * Runs on every profile; with nothing configured it does nothing. Misconfigured accounts (missing
 * fields, password under {@value #MIN_PASSWORD_LENGTH} characters) fail startup rather than being
 * skipped silently.
 */
@Slf4j
@Component
@EnableConfigurationProperties(BootstrapAccountsProperties.class)
@Order(0)
@RequiredArgsConstructor
public class AccountBootstrap implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final UserService userService;
    private final AppSettingsService appSettingsService;
    private final BootstrapAccountsProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        if (properties.registrationClosed() && appSettingsService.isRegistrationEnabled()) {
            appSettingsService.setRegistrationEnabled(false);
            log.info("Self-registration closed (game.bootstrap.registration-closed)");
        }
        properties.accountsOrEmpty().forEach(this::ensureAccount);
    }

    private void ensureAccount(BootstrapAccountsProperties.Account account) {
        String username = require(account.username(), "username", "?");
        if (userRepository.existsByUsername(username)) {
            log.debug("Bootstrap account '{}' already exists, leaving it unchanged", username);
            return;
        }
        String email = require(account.email(), "email", username);
        String password = require(account.password(), "password", username);
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Bootstrap account '" + username + "': password must be at least "
                    + MIN_PASSWORD_LENGTH + " characters");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException("Bootstrap account '" + username + "': email " + email + " is already used by another account");
        }
        Role role = account.role() == null ? Role.PLAYER : account.role();

        userService.createAccount(username, email, password, role, null);
        log.info("Created bootstrap account '{}' ({})", username, role);
    }

    private static String require(@Nullable String value, String field, String username) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Bootstrap account '" + username + "': " + field + " must be set");
        }
        return value;
    }
}
