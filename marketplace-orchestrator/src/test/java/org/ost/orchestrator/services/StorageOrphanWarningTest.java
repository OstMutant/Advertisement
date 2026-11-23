package org.ost.orchestrator.services;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The warning is logged only when a transaction rolls back after files were stored, and is never registered outside a transaction. */
class StorageOrphanWarningTest {

    private static final EntityRef REF = new EntityRef(EntityType.ADVERTISEMENT, 7L);

    private final StorageOrphanWarning warning = new StorageOrphanWarning();
    private final Logger logger = (Logger) LoggerFactory.getLogger(StorageOrphanWarning.class);
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void captureLog() {
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseLogAndTransaction() {
        logger.detachAppender(appender);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void rolledBackTransaction_logsTheOrphanWarning() {
        TransactionSynchronizationManager.initSynchronization();
        warning.registerOnRollback(REF);

        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).contains("may be orphaned").contains(REF.toString());
        });
    }

    @Test
    void committedTransaction_logsNothing() {
        TransactionSynchronizationManager.initSynchronization();
        warning.registerOnRollback(REF);

        complete(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(appender.list).isEmpty();
    }

    @Test
    void noTransaction_registersNothingAndDoesNotFail() {
        assertThatCode(() -> warning.registerOnRollback(REF)).doesNotThrowAnyException();
        assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
    }

    private static void complete(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(synchronization -> synchronization.afterCompletion(status));
    }
}
