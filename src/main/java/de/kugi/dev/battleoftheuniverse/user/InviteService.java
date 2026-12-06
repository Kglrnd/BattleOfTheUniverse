package de.kugi.dev.battleoftheuniverse.user;

import de.kugi.dev.battleoftheuniverse.user.dto.InviteLinkView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * One-time invite links: a link lets whoever opens it set the password of one specific account,
 * exactly once, within {@code game.invite.validity} (default 24h). Used to hand out closed-beta
 * accounts without ever sending a password around, and doubles as an admin-issued password reset.
 *
 * <p>Only a SHA-256 of the token is stored, so the database alone can't be used to redeem a link.
 * Issuing a new link for a user replaces any link still pending for them.
 */
@Service
public class InviteService {

    static final String INVALID_MESSAGE = "Invite link is invalid or expired";
    private static final int TOKEN_BYTES = 32;

    private final InviteTokenRepository inviteTokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Duration validity;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public InviteService(InviteTokenRepository inviteTokenRepository, UserRepository userRepository, PasswordEncoder passwordEncoder,
                         @Value("${game.invite.validity:PT24H}") Duration validity) {
        this(inviteTokenRepository, userRepository, passwordEncoder, validity, Clock.systemUTC());
    }

    InviteService(InviteTokenRepository inviteTokenRepository, UserRepository userRepository, PasswordEncoder passwordEncoder,
                  Duration validity, Clock clock) {
        if (validity.isNegative() || validity.isZero()) {
            throw new IllegalArgumentException("game.invite.validity must be positive, was " + validity);
        }
        this.inviteTokenRepository = inviteTokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validity = validity;
        this.clock = clock;
    }

    /** Issues a new link for the user, invalidating any pending one. The returned token is not retrievable later. */
    @Transactional
    public InviteLinkView issue(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Instant now = clock.instant();
        Instant expiresAt = now.plus(validity);
        inviteTokenRepository.deleteByUserId(userId);
        inviteTokenRepository.save(new InviteToken(userId, hash(token), expiresAt, now));
        return new InviteLinkView(token, expiresAt);
    }

    /** The account a still-valid link belongs to (404 for unknown, expired or used links, without saying which). */
    @Transactional(readOnly = true)
    public User userFor(String token) {
        InviteToken invite = inviteTokenRepository.findByTokenHash(hash(token))
                .filter(t -> !t.isExpired(clock.instant()))
                .orElseThrow(InviteService::invalid);
        return userRepository.findById(invite.getUserId())
                .filter(User::isActive)
                .orElseThrow(InviteService::invalid);
    }

    /** Sets the account's password and consumes the link. */
    @Transactional
    public User redeem(String token, String newPassword) {
        User user = userFor(token);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        inviteTokenRepository.deleteByUserId(user.getId());
        return user;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, INVALID_MESSAGE);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
