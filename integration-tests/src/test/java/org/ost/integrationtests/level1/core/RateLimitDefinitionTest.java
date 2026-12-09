package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.counter.CounterDefinition;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** A limit hands its name and window to the counter that holds its counts. */
class RateLimitDefinitionTest {

    @Test
    void counterDefinition_carriesNameAndWindow() {
        assertThat(new RateLimitDefinition("api-writes", 60, Duration.ofMinutes(1)).counterDefinition())
                .isEqualTo(new CounterDefinition("api-writes", Duration.ofMinutes(1)));
    }
}
