package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.counter.CounterDefinition;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A limit hands its name and window to the counter that holds its counts and refuses a maximum or a window that is not positive. */
class RateLimitDefinitionTest {

    @Test
    void counterDefinition_carriesNameAndWindow() {
        assertThat(new RateLimitDefinition("api-writes", 60, Duration.ofMinutes(1)).counterDefinition())
                .isEqualTo(new CounterDefinition("api-writes", Duration.ofMinutes(1)));
    }

    @Test
    void constructor_maximumNotPositive_isRefusedWithTheName() {
        assertThatThrownBy(() -> new RateLimitDefinition("api-writes", 0, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("api-writes");
        assertThatThrownBy(() -> new RateLimitDefinition("api-writes", -1, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_windowNotPositive_isRefused() {
        assertThatThrownBy(() -> new RateLimitDefinition("api-writes", 60, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitDefinition("api-writes", 60, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
