package org.ost.marketplace.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ost.marketplace.config.SecurityConfig.arrivedOnSeparateManagementPort;

/** Checks that only a request on a management port separate from the application port counts as one on it. */
class SecurityConfigTest {

    @Test
    void noManagementPortSet_noRequestCountsAsOnIt() {
        assertThat(arrivedOnSeparateManagementPort(8080, 8080, -1)).isFalse();
    }

    @Test
    void managementPortEqualToApplicationPort_noRequestCountsAsOnIt() {
        assertThat(arrivedOnSeparateManagementPort(8080, 8080, 8080)).isFalse();
    }

    @Test
    void separateManagementPort_onlyRequestsOnItCount() {
        assertThat(arrivedOnSeparateManagementPort(8081, 8080, 8081)).isTrue();
        assertThat(arrivedOnSeparateManagementPort(8080, 8080, 8081)).isFalse();
    }
}
