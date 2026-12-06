package de.kugi.dev.battleoftheuniverse.catalog;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Global game-speed factor ({@code game.speed}, env {@code GAME_SPEED}; default 1): every
 * duration (construction, research, shipyard, defense, fleet travel) is divided by it and every
 * production rate multiplied by it, so e.g. 1000 turns a one-hour build into under four seconds
 * and an hour's worth of mining into a few seconds' worth. Balance data in the catalog stays
 * authored at normal speed; this is purely a deployment knob (fast test rounds, closed betas).
 *
 * <p>Durations never drop below one second. Note that due jobs are completed by schedulers that
 * poll every few seconds, so at very high factors that poll interval, not the scaled duration,
 * is what players actually wait.
 */
@Component
public class GameSpeed {

    /** Speed factor 1 - for tests and callers that construct services by hand. */
    public static final GameSpeed NORMAL = new GameSpeed(1.0);

    private final double factor;

    public GameSpeed(@Value("${game.speed:1}") double factor) {
        if (!(factor > 0) || Double.isInfinite(factor)) {
            throw new IllegalArgumentException("game.speed must be a positive number, was " + factor);
        }
        this.factor = factor;
    }

    public double factor() {
        return factor;
    }

    /** A duration authored at normal speed, scaled to this game speed (at least one second). */
    public long scaleSeconds(double seconds) {
        return Math.max(1, Math.round(seconds / factor));
    }

    public Duration scale(Duration duration) {
        return Duration.ofSeconds(scaleSeconds(duration.toMillis() / 1000.0));
    }

    /** A per-hour rate authored at normal speed, scaled to this game speed. */
    public double scaleRate(double perHour) {
        return perHour * factor;
    }
}
