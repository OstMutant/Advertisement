package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.config.AssistantLimitProperties;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.spi.CounterPort;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** A delegated pass is counted per account, separately for creations and deletions; any other caller is never refused. */
@ExtendWith(MockitoExtension.class)
class AssistantWriteLimitsTest {

    private static final Long ACCOUNT = 1L;
    private static final Long OTHER_ACCOUNT = 2L;

    @Mock private CredentialScopeHook credentialScopeHook;
    @Mock private ComponentFactory<CounterPort> counterPorts;

    private AssistantWriteLimits limits;

    @BeforeEach
    void setUp() {
        when(counterPorts.findIfAvailable()).thenReturn(Optional.empty());
        limits = new AssistantWriteLimits(credentialScopeHook, new RateLimiterFactory(counterPorts), new AssistantLimitProperties(2, 1, 2, 1));
    }

    @Test
    void creations_overTheDailyNumber_areRefused() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(true);
        limits.countCreation(ACCOUNT);
        limits.countCreation(ACCOUNT);

        assertThatThrownBy(() -> limits.countCreation(ACCOUNT)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void deletions_haveABudgetOfTheirOwn() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(true);
        limits.countCreation(ACCOUNT);
        limits.countCreation(ACCOUNT);

        assertThatCode(() -> limits.countDeletion(ACCOUNT)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limits.countDeletion(ACCOUNT)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void anotherAccount_hasItsOwnBudget() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(true);
        limits.countDeletion(ACCOUNT);

        assertThatCode(() -> limits.countDeletion(OTHER_ACCOUNT)).doesNotThrowAnyException();
    }

    @Test
    void profileCreations_overTheDailyNumber_areRefused() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(true);
        limits.countProfileCreation(ACCOUNT);
        limits.countProfileCreation(ACCOUNT);

        assertThatThrownBy(() -> limits.countProfileCreation(ACCOUNT)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void profileDeletions_haveABudgetOfTheirOwn() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(true);
        limits.countProfileDeletion(ACCOUNT);

        assertThatThrownBy(() -> limits.countProfileDeletion(ACCOUNT)).isInstanceOf(TooManyAttemptsException.class);
        assertThatCode(() -> limits.countDeletion(ACCOUNT)).doesNotThrowAnyException();
    }

    @Test
    void aCallerWithoutAPass_isNeverCounted() {
        when(credentialScopeHook.isDelegatedPass()).thenReturn(false);

        assertThatCode(() -> {
            for (int i = 0; i < 5; i++) {
                limits.countCreation(ACCOUNT);
                limits.countDeletion(ACCOUNT);
                limits.countProfileCreation(ACCOUNT);
                limits.countProfileDeletion(ACCOUNT);
            }
        }).doesNotThrowAnyException();
    }
}
