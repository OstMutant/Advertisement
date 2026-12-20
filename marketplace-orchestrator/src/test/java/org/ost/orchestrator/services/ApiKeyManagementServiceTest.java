package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.apikey.dto.ApiKeySummaryDto;
import org.ost.platform.apikey.spi.ApiKeyPort;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests that ApiKeyManagementService delegates to ApiKeyPort and reports empty or false when the starter is absent. */
@ExtendWith(MockitoExtension.class)
class ApiKeyManagementServiceTest {

    private static final Long USER_ID = 10L;

    @Mock private ComponentFactory<ApiKeyPort> apiKeyPortFactory;
    @Mock private ApiKeyPort apiKeyPort;

    private ApiKeyManagementService service;

    @BeforeEach
    void setUp() {
        service = new ApiKeyManagementService(apiKeyPortFactory);
        lenient().when(apiKeyPortFactory.get()).thenReturn(apiKeyPort);
        lenient().when(apiKeyPortFactory.findIfAvailable()).thenReturn(Optional.of(apiKeyPort));
    }

    @Test
    void create_delegatesToPort() {
        when(apiKeyPort.create(USER_ID, "label")).thenReturn("raw-key");

        String rawKey = service.create(USER_ID, "label");

        assertThat(rawKey).isEqualTo("raw-key");
    }

    @Test
    void create_labelWithSpacesAtTheEnds_passesAStrippedLabelToThePort() {
        ArgumentCaptor<String> label = ArgumentCaptor.forClass(String.class);

        service.create(USER_ID, "  work  ");

        verify(apiKeyPort).create(eq(USER_ID), label.capture());
        assertThat(label.getValue()).isEqualTo("work");
    }

    @Test
    void create_absentLabel_staysAbsent() {
        service.create(USER_ID, null);

        verify(apiKeyPort).create(USER_ID, null);
    }

    @Test
    void resolveActorId_portAvailable_delegatesToPort() {
        when(apiKeyPort.resolveActorId("raw-key")).thenReturn(Optional.of(USER_ID));

        Optional<Long> resolved = service.resolveActorId("raw-key");

        assertThat(resolved).contains(USER_ID);
    }

    @Test
    void resolveActorId_starterAbsent_returnsEmpty() {
        when(apiKeyPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.resolveActorId("raw-key")).isEmpty();
    }

    @Test
    void listForActor_delegatesToPort() {
        ApiKeySummaryDto summary = new ApiKeySummaryDto(1L, "abc1234567", "label", Instant.now(), null, null);
        when(apiKeyPort.listForActor(USER_ID, false)).thenReturn(List.of(summary));

        List<ApiKeySummaryDto> keys = service.listForActor(USER_ID, false);

        assertThat(keys).containsExactly(summary);
    }

    @Test
    void listForActor_includeRevoked_passesTrueToPort() {
        ApiKeySummaryDto summary = new ApiKeySummaryDto(1L, "abc1234567", "label", Instant.now(), null, Instant.now());
        when(apiKeyPort.listForActor(USER_ID, true)).thenReturn(List.of(summary));

        List<ApiKeySummaryDto> keys = service.listForActor(USER_ID, true);

        assertThat(keys).containsExactly(summary);
    }

    @Test
    void revoke_delegatesToPort() {
        service.revoke(USER_ID, 5L);

        verify(apiKeyPort).revoke(USER_ID, 5L);
    }

    @Test
    void isAvailable_portPresent_returnsTrue() {
        assertThat(service.isAvailable()).isTrue();
    }

    @Test
    void isAvailable_starterAbsent_returnsFalse() {
        when(apiKeyPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.isAvailable()).isFalse();
    }
}
