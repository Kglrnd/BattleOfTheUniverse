package de.kugi.dev.battleoftheuniverse.catalog;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameSpeedTest {

    @Test
    void normalSpeedLeavesValuesUnchanged() {
        assertThat(GameSpeed.NORMAL.scaleSeconds(90)).isEqualTo(90);
        assertThat(GameSpeed.NORMAL.scale(Duration.ofMinutes(2))).isEqualTo(Duration.ofMinutes(2));
        assertThat(GameSpeed.NORMAL.scaleRate(30.0)).isEqualTo(30.0);
    }

    @Test
    void fasterSpeedShortensDurationsAndRaisesRates() {
        GameSpeed speed = new GameSpeed(1000);

        assertThat(speed.scaleSeconds(3600)).isEqualTo(4);
        assertThat(speed.scale(Duration.ofHours(10))).isEqualTo(Duration.ofSeconds(36));
        assertThat(speed.scaleRate(30.0)).isEqualTo(30_000.0);
    }

    @Test
    void durationsNeverDropBelowOneSecond() {
        assertThat(new GameSpeed(1000).scaleSeconds(60)).isEqualTo(1);
        assertThat(new GameSpeed(1000).scale(Duration.ofSeconds(1))).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void rejectsNonPositiveFactors() {
        assertThatThrownBy(() -> new GameSpeed(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GameSpeed(-2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GameSpeed(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
