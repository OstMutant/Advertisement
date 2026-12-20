package org.ost.orchestrator.cache;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.model.EntityRef;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/** Tells every public content cache which entity changed, after the commit when a transaction is open. */
@Service
@RequiredArgsConstructor
public class PublicContentCacheInvalidator {

    private final List<PublicContentCache<?, ?>> caches;

    public void changed(@NonNull EntityRef ref) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            tellCaches(ref);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                tellCaches(ref);
            }
        });
    }

    private void tellCaches(EntityRef ref) {
        caches.forEach(cache -> cache.changed(ref));
    }
}
