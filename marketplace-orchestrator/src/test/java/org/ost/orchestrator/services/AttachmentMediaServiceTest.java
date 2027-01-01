package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.attachment.spi.AttachmentAuditPort;
import org.ost.platform.attachment.spi.AttachmentPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.OptionalComponentUnavailableException;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests that AttachmentMediaService passes stripped video addresses to AttachmentPort, answers no snapshot media when the attachment audit port is absent, and fails a write lookup as unavailable without the attachment port. */
@ExtendWith(MockitoExtension.class)
class AttachmentMediaServiceTest {

    private static final Long ENTITY_ID = 1L;
    private static final String PADDED_URL = "  https://youtu.be/abcdefghijk  ";
    private static final String STRIPPED_URL = "https://youtu.be/abcdefghijk";

    @Mock private ComponentFactory<AttachmentPort> attachmentPortFactory;
    @Mock private ComponentFactory<AttachmentAuditPort> attachmentAuditPortFactory;
    @Mock private AttachmentSnapshotReaderService attachmentSnapshotReaderService;
    @Mock private AttachmentPort attachmentPort;

    private AttachmentMediaService service;

    @BeforeEach
    void setUp() {
        service = new AttachmentMediaService(attachmentPortFactory, attachmentAuditPortFactory, attachmentSnapshotReaderService);
        lenient().when(attachmentPortFactory.get()).thenReturn(attachmentPort);
        lenient().when(attachmentPortFactory.findIfAvailable()).thenReturn(Optional.of(attachmentPort));
    }

    @Test
    void addVideoTemp_addressWithSpacesAtTheEnds_passesAStrippedAddressToThePort() {
        service.addVideoTemp(PADDED_URL);

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(attachmentPort).addVideoTemp(url.capture());
        assertThat(url.getValue()).isEqualTo(STRIPPED_URL);
    }

    @Test
    void addVideo_addressWithSpacesAtTheEnds_passesAStrippedAddressToThePort() {
        service.addVideo(EntityType.ADVERTISEMENT, ENTITY_ID, PADDED_URL);

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(attachmentPort).addVideo(eq(EntityType.ADVERTISEMENT), eq(ENTITY_ID), url.capture());
        assertThat(url.getValue()).isEqualTo(STRIPPED_URL);
    }

    @Test
    void getMediaStateForSnapshot_auditPortAbsent_returnsNull() {
        when(attachmentAuditPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.getMediaStateForSnapshot(new EntityRef(EntityType.ADVERTISEMENT, ENTITY_ID), 50L)).isNull();
    }

    @Test
    void getChangesBySnapshotId_auditPortAbsent_returnsNoChanges() {
        when(attachmentAuditPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.getChangesBySnapshotId(50L)).isEmpty();
    }
    @Test
    void getByEntityIdForWrite_starterAbsent_failsAsUnavailable() {
        when(attachmentPortFactory.get()).thenThrow(OptionalComponentUnavailableException.class);

        assertThatThrownBy(() -> service.getByEntityIdForWrite(EntityType.ADVERTISEMENT, ENTITY_ID))
                .isInstanceOf(OptionalComponentUnavailableException.class);
    }
}
