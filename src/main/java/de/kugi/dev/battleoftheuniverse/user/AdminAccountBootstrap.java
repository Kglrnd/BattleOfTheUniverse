package de.kugi.dev.battleoftheuniverse.user;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the initial admin account from {@link AdminAccountProperties} on startup, so a fresh
 * production deployment (where {@link DevAccountSeeder} doesn't run) has an admin without a manual
 * SQL insert. Idempotent: if an account with that username already exists, nothing is touched -
 * in particular its password and role are never overwritten, so the environment variables can stay
 * set across restarts. Does nothing when no username is configured.
 */
@Slf4j
@Component
@EnableConfigurationProperties(AdminAccountProperties.class)
@Order(0)
@RequiredArgsConstructor
public class AdminAccountBootstrap implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminAccountProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        String username = properties.username();
        if (username == null || username.isBlank()) {
            return;
        }
        if (userRepository.existsByUsername(username)) {
            log.debug("Admin account '{}' already exists, leaving it unchanged", username);
            return;
        }
        String email = properties.email();
        String password = properties.password();
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("game.admin.email (ADMIN_EMAIL) must be set when game.admin.username is set");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "game.admin.password (ADMIN_PASSWORD) must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }

        User admin = new User(username, email, passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);
        log.info("Created initial admin account '{}'", username);
    }
}
