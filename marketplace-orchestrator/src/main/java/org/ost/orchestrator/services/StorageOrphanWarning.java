package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.model.EntityRef;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Logs an error when the surrounding transaction rolls back after files were already written to storage, since a rollback deletes none of them. */
@Slf4j
@Component
public class StorageOrphanWarning {

    // isSynchronizationActive() guard is required -- registerSynchronization() throws outside a real transaction.
    public void registerOnRollback(@NonNull EntityRef entityRef) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    log.error("Transaction rolled back after attachment files were stored for {} — "
                            + "S3 files may be orphaned (no attachment row was persisted); "
                            + "AttachmentCleanupService's scheduled sweep will reap them", entityRef);
                }
            }
        });
    }
}
