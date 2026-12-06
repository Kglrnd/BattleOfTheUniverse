package de.kugi.dev.battleoftheuniverse.planet;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UniverseSizeTest {

    @Test
    void configuredGalaxyCountBoundsCoordinates() {
        UniverseSize twoGalaxies = new UniverseSize(2);

        assertThat(twoGalaxies.galaxies()).isEqualTo(2);
        assertThat(twoGalaxies.isInBounds(2, SystemLayout.SYSTEMS_PER_GALAXY)).isTrue();
        assertThat(twoGalaxies.isInBounds(3, 1)).isFalse();
    }

    @Test
    void rejectsLessThanOneGalaxy() {
        assertThatThrownBy(() -> new UniverseSize(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
