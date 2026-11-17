package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.config.TaxonProperties;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.repository.TaxonRepository;
import org.ost.taxon.repository.TaxonTranslationRepository;
import org.ost.taxon.services.TaxonService;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A restore that loses the race (the row still read as deleted, then restored by another session first) fails and records no audit entry. */
@ExtendWith(MockitoExtension.class)
class TaxonServiceRestoreRaceTest {

    @Mock private TaxonRepository taxonRepository;
    @Mock private TaxonTranslationRepository translationRepository;
    @Mock private TaxonProperties properties;
    @Mock private ComponentFactory<AuditPort> auditPortFactory;
    @Mock private AuditPort auditPort;

    @Test
    void restore_rowReadAsDeletedButAlreadyRestored_throwsNotDeletedAndRecordsNoAudit() {
        TaxonService service = new TaxonService(taxonRepository, translationRepository, properties, auditPortFactory);
        Taxon stillDeletedWhenRead = Taxon.builder().id(1L).type(TaxonType.CATEGORY).code("c").deletedAt(Instant.now()).build();
        when(taxonRepository.findByIds(Set.of(1L))).thenReturn(List.of(stillDeletedWhenRead));
        when(taxonRepository.restore(1L)).thenReturn(0);

        assertThatThrownBy(() -> service.restore(1L, 99L)).isInstanceOf(TaxonNotDeletedException.class);

        verifyNoInteractions(auditPortFactory, translationRepository);
    }

    @Test
    void restore_succeeds_recordsExactlyOneAuditEntry() {
        TaxonService service = new TaxonService(taxonRepository, translationRepository, properties, auditPortFactory);
        Taxon deleted = Taxon.builder().id(1L).type(TaxonType.CATEGORY).code("c").deletedAt(Instant.now()).build();
        when(taxonRepository.findByIds(Set.of(1L))).thenReturn(List.of(deleted));
        when(taxonRepository.restore(1L)).thenReturn(1);
        when(translationRepository.findAllByTaxonId(1L)).thenReturn(List.of());

        service.restore(1L, 99L);

        ArgumentCaptor<Consumer<AuditPort>> recorded = ArgumentCaptor.captor();
        verify(auditPortFactory, times(1)).ifAvailable(recorded.capture());
        recorded.getValue().accept(auditPort);
        verify(auditPort, times(1)).captureRestore(eq(1L), any(), eq(99L));
    }
}
