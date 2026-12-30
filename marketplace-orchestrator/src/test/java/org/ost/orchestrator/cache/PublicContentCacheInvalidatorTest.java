package org.ost.orchestrator.cache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** {@link PublicContentCacheInvalidator} tells every cache of a change, inside a transaction only after the commit. */
class PublicContentCacheInvalidatorTest {

    @AfterEach
    void endSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void changed_tellsEveryCache() {
        PublicContentCache<?, ?> first = mock(PublicContentCache.class);
        PublicContentCache<?, ?> second = mock(PublicContentCache.class);
        EntityRef ref = new EntityRef(EntityType.ADVERTISEMENT, 1L);

        new PublicContentCacheInvalidator(List.of(first, second)).changed(ref);

        verify(first).changed(ref);
        verify(second).changed(ref);
    }

    @Test
    void changed_insideATransaction_tellsTheCachesOnlyAfterTheCommit() {
        PublicContentCache<?, ?> cache = mock(PublicContentCache.class);
        EntityRef ref = new EntityRef(EntityType.ADVERTISEMENT, 1L);
        TransactionSynchronizationManager.initSynchronization();

        new PublicContentCacheInvalidator(List.of(cache)).changed(ref);

        verify(cache, never()).changed(ref);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(cache).changed(ref);
    }
}
