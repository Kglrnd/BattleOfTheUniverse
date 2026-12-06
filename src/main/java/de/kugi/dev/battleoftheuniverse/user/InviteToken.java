package de.kugi.dev.battleoftheuniverse.user;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/** A pending one-time invite link for one user (at most one per user); see {@link InviteService}. */
@Entity
@Table(name = "invite_tokens")
@Getter
@NoArgsConstructor
public class InviteToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    private Long userId;

    /** SHA-256 (hex) of the token handed out in the link; the token itself is never persisted. */
    private String tokenHash;

    private Instant expiresAt;

    private Instant createdAt;

    InviteToken(Long userId, String tokenHash, Instant expiresAt, Instant createdAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
