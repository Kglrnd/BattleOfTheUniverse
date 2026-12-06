package de.kugi.dev.battleoftheuniverse.user;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection for the login: after {@code game.login.max-failures} (default 5) failed
 * attempts for one username within {@code game.login.lock-duration} (default 15 min), that username
 * is locked for the lock duration - even the correct password is refused (Spring Security sees the
 * account as locked, see {@link UserDetailsServiceImpl}). A successful login clears the count.
 *
 * <p>Keyed by username, not IP: the IP behind the reverse proxies isn't trustworthy enough to key
 * on, and per-username locking is what stops guessing one player's password. The trade-off is that
 * someone who knows a username can keep that account locked by failing on purpose. In memory only:
 * a restart clears all locks, which is fine for a single-instance deployment.
 */
@Service
public class LoginAttemptService {

    /** Bounds memory when someone sprays random usernames; expired entries are pruned first. */
    private static final int MAX_TRACKED_USERNAMES = 10_000;

    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptService(@Value("${game.login.max-failures:5}") int maxFailures,
                               @Value("${game.login.lock-duration:PT15M}") Duration lockDuration) {
        this(maxFailures, lockDuration, Clock.systemUTC());
    }

    LoginAttemptService(int maxFailures, Duration lockDuration, Clock clock) {
        if (maxFailures < 1 || lockDuration.isNegative() || lockDuration.isZero()) {
            throw new IllegalArgumentException("game.login.max-failures must be >= 1 and game.login.lock-duration positive");
        }
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
        this.clock = clock;
    }

    public boolean isLocked(String username) {
        Attempts current = attempts.get(key(username));
        return current != null && current.lockedUntil() != null && clock.instant().isBefore(current.lockedUntil());
    }

    public void recordFailure(String username) {
        Instant now = clock.instant();
        if (attempts.size() >= MAX_TRACKED_USERNAMES) {
            attempts.values().removeIf(a -> a.isStale(now, lockDuration));
            if (attempts.size() >= MAX_TRACKED_USERNAMES) {
                attempts.clear();
            }
        }
        attempts.compute(key(username), (k, current) -> {
            Attempts base = current == null || current.isStale(now, lockDuration) ? new Attempts(0, now, null) : current;
            int failures = base.failures() + 1;
            return failures >= maxFailures
                    ? new Attempts(0, now, now.plus(lockDuration))
                    : new Attempts(failures, base.windowStart(), base.lockedUntil());
        });
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    private static String key(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }

    /** {@code windowStart}: first failure of the current counting window. */
    private record Attempts(int failures, Instant windowStart, @Nullable Instant lockedUntil) {

        /** A finished lock, or failures that are older than one window - start counting afresh. */
        boolean isStale(Instant now, Duration window) {
            if (lockedUntil != null) {
                return !now.isBefore(lockedUntil);
            }
            return !now.isBefore(windowStart.plus(window));
        }
    }
}
