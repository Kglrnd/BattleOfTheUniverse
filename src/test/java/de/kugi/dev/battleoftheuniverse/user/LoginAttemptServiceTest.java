package de.kugi.dev.battleoftheuniverse.user;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptServiceTest {

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-06T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptService service = new LoginAttemptService(3, Duration.ofMinutes(15), clock);

    @Test
    void locksAfterTheMaximumNumberOfFailuresAndUnlocksAfterTheLockDuration() {
        service.recordFailure("Bloody");
        service.recordFailure("bloody");
        assertThat(service.isLocked("Bloody")).isFalse();

        service.recordFailure(" BLOODY ");
        assertThat(service.isLocked("Bloody")).as("usernames are compared case-insensitively").isTrue();

        clock.advance(Duration.ofMinutes(14));
        assertThat(service.isLocked("Bloody")).isTrue();
        clock.advance(Duration.ofMinutes(1));
        assertThat(service.isLocked("Bloody")).isFalse();

        service.recordFailure("Bloody");
        assertThat(service.isLocked("Bloody")).as("counting starts afresh after a lock").isFalse();
    }

    @Test
    void successClearsTheFailureCount() {
        service.recordFailure("deadlysilence");
        service.recordFailure("deadlysilence");
        service.recordSuccess("deadlysilence");
        service.recordFailure("deadlysilence");

        assertThat(service.isLocked("deadlysilence")).isFalse();
    }

    @Test
    void failuresOlderThanOneWindowAreForgotten() {
        service.recordFailure("deadlysilence");
        service.recordFailure("deadlysilence");
        clock.advance(Duration.ofMinutes(16));
        service.recordFailure("deadlysilence");

        assertThat(service.isLocked("deadlysilence")).isFalse();
    }

    @Test
    void locksAreTrackedPerUsername() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure("Bloody");
        }
        assertThat(service.isLocked("deadlysilence")).isFalse();
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new LoginAttemptService(0, Duration.ofMinutes(15))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LoginAttemptService(5, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
}
