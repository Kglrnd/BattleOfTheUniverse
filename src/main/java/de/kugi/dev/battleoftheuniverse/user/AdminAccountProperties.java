package de.kugi.dev.battleoftheuniverse.user;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Initial admin account for non-dev deployments ({@code game.admin.*}, typically fed from the
 * {@code ADMIN_USERNAME}/{@code ADMIN_EMAIL}/{@code ADMIN_PASSWORD} environment variables).
 * Left unset, no admin is created. See {@link AdminAccountBootstrap}.
 */
@ConfigurationProperties(prefix = "game.admin")
public record AdminAccountProperties(@Nullable String username, @Nullable String email, @Nullable String password) {
}
