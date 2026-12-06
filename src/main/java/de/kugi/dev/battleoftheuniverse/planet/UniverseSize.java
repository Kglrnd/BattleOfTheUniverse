package de.kugi.dev.battleoftheuniverse.planet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How many galaxies the universe has ({@code game.universe.galaxies}, env {@code GAME_UNIVERSE_GALAXIES};
 * default {@value SystemLayout#DEFAULT_GALAXY_COUNT}). Bounds random starter-planet placement, the
 * system view and every coordinate check. Shrinking it on a running game strands planets in the cut
 * galaxies - meant to be chosen once per deployment (e.g. 2 for a small closed beta).
 */
@Component
public class UniverseSize {

    public static final UniverseSize DEFAULT = new UniverseSize(SystemLayout.DEFAULT_GALAXY_COUNT);

    private final int galaxies;

    public UniverseSize(@Value("${game.universe.galaxies:" + SystemLayout.DEFAULT_GALAXY_COUNT + "}") int galaxies) {
        if (galaxies < 1) {
            throw new IllegalArgumentException("game.universe.galaxies must be at least 1, was " + galaxies);
        }
        this.galaxies = galaxies;
    }

    public int galaxies() {
        return galaxies;
    }

    public int systemsPerGalaxy() {
        return SystemLayout.SYSTEMS_PER_GALAXY;
    }

    boolean isInBounds(int galaxy, int system) {
        return galaxy >= 1 && galaxy <= galaxies && system >= 1 && system <= SystemLayout.SYSTEMS_PER_GALAXY;
    }
}
