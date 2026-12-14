package org.ost.integrationtests.support;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Runs two operations so that they overlap: the first keeps its transaction open until the second is seen blocked on a lock or finished, then commits. */
public final class OverlappingTransactions {

    private static final int WAIT_SECONDS = 20;

    private OverlappingTransactions() {
    }

    /** What each operation ended with ({@code null} for success) and whether the second one was blocked while the first was still open. */
    public record Outcome(Throwable first, Throwable second, boolean secondWasBlocked) {
    }

    public static Outcome run(PlatformTransactionManager transactionManager, JdbcClient jdbcClient, Runnable first, Runnable second) {
        CountDownLatch firstDone = new CountDownLatch(1);
        AtomicReference<Future<?>> secondFuture = new AtomicReference<>();
        AtomicBoolean blocked = new AtomicBoolean();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> firstFuture = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                first.run();
                firstDone.countDown();
                blocked.set(awaitSecondBlockedOrFinished(jdbcClient, secondFuture));
            }));
            if (!awaitLatch(firstDone)) {
                return new Outcome(failureOf(firstFuture), null, false);
            }
            secondFuture.set(executor.submit(second));
            return new Outcome(failureOf(firstFuture), failureOf(secondFuture.get()), blocked.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private static boolean awaitLatch(CountDownLatch latch) {
        try {
            return latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for the first operation", e);
        }
    }

    // True when the second operation was seen waiting on a lock, false when it finished without waiting; fails when neither happens in time.
    private static boolean awaitSecondBlockedOrFinished(JdbcClient jdbcClient, AtomicReference<Future<?>> secondFuture) {
        Instant deadline = Instant.now().plusSeconds(WAIT_SECONDS);
        while (Instant.now().isBefore(deadline)) {
            Future<?> second = secondFuture.get();
            if (second != null) {
                if (second.isDone()) {
                    return false;
                }
                if (jdbcClient.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Long.class).single() > 0) {
                    return true;
                }
            }
            pause();
        }
        throw new AssertionError("the second operation neither blocked nor finished");
    }

    private static void pause() {
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for the second operation", e);
        }
    }

    private static Throwable failureOf(Future<?> future) {
        try {
            future.get(WAIT_SECONDS, TimeUnit.SECONDS);
            return null;
        } catch (ExecutionException e) {
            return e.getCause();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for an operation", e);
        } catch (TimeoutException e) {
            throw new AssertionError("an operation did not finish in time", e);
        }
    }
}
