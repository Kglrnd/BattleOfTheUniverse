package de.kugi.dev.battleoftheuniverse.message.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * A player's support request from the in-game support bubble; delivered to every active admin.
 * {@code context} is client-collected diagnostics (current page, app version, browser) appended to the body.
 */
public record SupportRequest(
        @Nullable @Size(max = 100) String subject,
        @NotBlank @Size(max = 3500) String body,
        @Nullable @Size(max = 400) String context
) {
}
