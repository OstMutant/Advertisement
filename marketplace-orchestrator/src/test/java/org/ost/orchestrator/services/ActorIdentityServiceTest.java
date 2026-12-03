package org.ost.orchestrator.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.user.spi.UserIdentityPort;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests that ActorIdentityService delegates to UserIdentityPort. */
@ExtendWith(MockitoExtension.class)
class ActorIdentityServiceTest {

    private static final String ISSUER = "https://issuer.example";
    private static final String SUBJECT = "subject-1";
    private static final Long ACTOR_ID = 10L;

    @Mock private UserIdentityPort identityPort;

    @InjectMocks private ActorIdentityService service;

    @Test
    void findActorId_delegatesToPort() {
        when(identityPort.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.of(ACTOR_ID));

        assertThat(service.findActorId(ISSUER, SUBJECT)).contains(ACTOR_ID);
    }

    @Test
    void subjectFor_delegatesToPort() {
        when(identityPort.subjectFor(ISSUER, ACTOR_ID)).thenReturn(SUBJECT);

        assertThat(service.subjectFor(ISSUER, ACTOR_ID)).isEqualTo(SUBJECT);
    }

    @Test
    void link_delegatesToPort() {
        service.link(ISSUER, SUBJECT, ACTOR_ID);

        verify(identityPort).link(ISSUER, SUBJECT, ACTOR_ID);
    }
}
