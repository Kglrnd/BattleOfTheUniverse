package de.kugi.dev.battleoftheuniverse.user.dto;

import java.time.Instant;

/** A freshly issued invite: the raw token (shown exactly once - only its hash is stored) and when it expires. */
public record InviteLinkView(String token, Instant expiresAt) {
}
