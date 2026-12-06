package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.InviteLinkView;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Provisions a deployment from configuration, for setups like a closed beta where only known
 * accounts may exist and nobody can self-register:
 * <ul>
 *   <li>creates each configured account (with its role and, like any registered player, a starter
 *       planet) unless an account with that username already exists - existing accounts are never
 *       modified, so the configuration can stay in place across restarts;</li>
 *   <li>an account configured without a password gets an unusable random one and a one-time
 *       invite link, written to the log, through which its owner sets their own password - so no
 *       password ever has to be written down or sent around;</li>
 *   <li>{@code inviteOnStartup} issues a fresh link for existing accounts on every startup (e.g. the
 *       first admin's link expired before it was used, or the admin forgot their password) - meant
 *       to be set temporarily;</li>
 *   <li>if {@code registrationClosed} is set, switches self-registration off on every startup (an
 *       admin can still reopen it at runtime, until the next restart).</li>
 * </ul>
 * Runs on every profile; with nothing configured it does nothing. Misconfigured accounts (missing
 * fields, a configured password under {@value #MIN_PASSWORD_LENGTH} characters) fail startup rather
 * than being skipped silently.
 */
@Slf4j
@Component
@EnableConfigurationProperties(BootstrapAccountsProperties.class)
@Order(0)
public class AccountBootstrap implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final UserService userService;
    private final AppSettingsService appSettingsService;
    private final InviteService inviteService;
    private final BootstrapAccountsProperties properties;
    private final String publicUrl;
    private final SecureRandom random = new SecureRandom();

    public AccountBootstrap(UserRepository userRepository, UserService userService, AppSettingsService appSettingsService,
                            InviteService inviteService, BootstrapAccountsProperties properties,
                            @Value("${game.public-url:}") String publicUrl) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.appSettingsService = appSettingsService;
        this.inviteService = inviteService;
        this.properties = properties;
        this.publicUrl = publicUrl.strip().replaceAll("/+$", "");
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.registrationClosed() && appSettingsService.isRegistrationEnabled()) {
            appSettingsService.setRegistrationEnabled(false);
            log.info("Self-registration closed (game.bootstrap.registration-closed)");
        }
        properties.accountsOrEmpty().forEach(this::ensureAccount);
        properties.inviteOnStartupOrEmpty().stream()
                .map(String::strip)
                .filter(username -> !username.isEmpty())
                .forEach(this::reissueInvite);
    }

    private void ensureAccount(BootstrapAccountsProperties.Account account) {
        String username = require(account.username(), "username", "?");
        if (userRepository.existsByUsername(username)) {
            log.debug("Bootstrap account '{}' already exists, leaving it unchanged", username);
            return;
        }
        String email = require(account.email(), "email", username);
        String password = account.password();
        boolean viaInvite = password == null || password.isBlank();
        if (!viaInvite && password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Bootstrap account '" + username + "': password must be at least "
                    + MIN_PASSWORD_LENGTH + " characters (or leave it empty to get an invite link)");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException("Bootstrap account '" + username + "': email " + email + " is already used by another account");
        }
        Role role = account.role() == null ? Role.PLAYER : account.role();

        UserView created = userService.createAccount(username, email, viaInvite ? unusablePassword() : password, role, null);
        log.info("Created bootstrap account '{}' ({})", username, role);
        if (viaInvite) {
            logInvite(username, inviteService.issue(created.id()));
        }
    }

    private void reissueInvite(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("game.bootstrap.invite-on-startup: no account named '" + username + "'"));
        logInvite(username, inviteService.issue(user.getId()));
    }

    private void logInvite(String username, InviteLinkView invite) {
        String path = "/invite/" + invite.token();
        if (publicUrl.isEmpty()) {
            log.info("Invite link for '{}' (valid until {}): <public URL>{} - set GAME_PUBLIC_URL to log the full link",
                    username, invite.expiresAt(), path);
        } else {
            log.info("Invite link for '{}' (valid until {}): {}{}", username, invite.expiresAt(), publicUrl, path);
        }
    }

    /** Random, never shown anywhere: the account is only reachable through its invite link until that is used. */
    private String unusablePassword() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String require(@Nullable String value, String field, String username) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Bootstrap account '" + username + "': " + field + " must be set");
        }
        return value;
    }
}
