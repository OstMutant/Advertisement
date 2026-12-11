package org.ost.integrationtests.level3.auth;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/** With the shared switch on, every limit of the REST stack and the sign-in server asks the installed counter port for its counter, each under its own name. */
@TestPropertySource(properties = "marketplace.rate-limit.shared=true")
class SharedCountersWiringTest extends AbstractAuthorizationServerTest {

    @MockitoSpyBean
    private CounterPort counterPort;

    @Test
    void everyLimit_takesItsCounterFromThePort_underItsOwnName() {
        ArgumentCaptor<CounterDefinition> requested = ArgumentCaptor.forClass(CounterDefinition.class);

        verify(counterPort, atLeastOnce()).counter(requested.capture());

        assertThat(requested.getAllValues()).extracting(CounterDefinition::name).containsExactlyInAnyOrder(
                "api-writes", "login-failures", "contact-reveals", "registration-failures", "registrations",
                "reviews", "replies", "client-registrations", "url-client-fetches",
                "assistant-ad-creations", "assistant-ad-deletions");
    }
}
