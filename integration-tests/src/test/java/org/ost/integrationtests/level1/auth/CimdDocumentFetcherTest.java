package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.cimd.CimdAddressPolicy;
import org.ost.auth.server.cimd.CimdDocumentFetcher;
import org.ost.auth.server.cimd.CimdDocumentGoneException;
import org.ost.auth.server.cimd.CimdFetchException;
import org.ost.integrationtests.support.CimdStubServer;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fetches against a loopback {@link CimdStubServer}: no Spring context, no database. */
class CimdDocumentFetcherTest {

    private static final Duration TIMEOUT = Duration.ofMillis(500);

    @Test
    void fetch_jsonDocument_returnsBody() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveJson("/client.json", "{\"a\":1}");

            assertThat(fetcher.fetch(URI.create(server.url("/client.json")))).isEqualTo("{\"a\":1}".getBytes(UTF_8));
        }
    }

    @Test
    void fetch_moreThanTheAllowedNumberAtOnce_failsTheExtraOnesAsBusy() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), Duration.ofSeconds(3))) {
            server.serveSlowJson("/slow.json", Duration.ofMillis(700), "{}");
            int callers = CimdDocumentFetcher.MAX_CONCURRENT_FETCHES + 2;
            ExecutorService executor = Executors.newFixedThreadPool(callers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        fetcher.fetch(URI.create(server.url("/slow.json")));
                        return true;
                    } catch (CimdFetchException e) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> result : results) {
                succeeded += result.get() ? 1 : 0;
            }
            executor.shutdownNow();

            assertThat(succeeded).isEqualTo(CimdDocumentFetcher.MAX_CONCURRENT_FETCHES);
            assertThat(server.requestCount("/slow.json")).isEqualTo(CimdDocumentFetcher.MAX_CONCURRENT_FETCHES);
        }
    }

    @Test
    void fetch_everyPermittedCallerToOneHost_isAskedAtOnce() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), Duration.ofSeconds(3))) {
            server.serveJsonOnceAllArrived("/slow.json", CimdDocumentFetcher.MAX_CONCURRENT_FETCHES, "{}");
            int callers = CimdDocumentFetcher.MAX_CONCURRENT_FETCHES;
            ExecutorService executor = Executors.newFixedThreadPool(callers);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        fetcher.fetch(URI.create(server.url("/slow.json")));
                        return true;
                    } catch (CimdFetchException e) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> result : results) {
                succeeded += result.get() ? 1 : 0;
            }
            executor.shutdownNow();

            assertThat(succeeded).isEqualTo(callers);
            assertThat(server.requestCount("/slow.json")).isEqualTo(CimdDocumentFetcher.MAX_CONCURRENT_FETCHES);
        }
    }

    @Test
    void fetch_notFoundOrGone_isReportedAsGone() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveStatus("/client.json", 404);
            server.serveStatus("/other.json", 410);
            server.serveStatus("/down.json", 503);

            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/client.json"))))
                    .isInstanceOf(CimdDocumentGoneException.class);
            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/other.json"))))
                    .isInstanceOf(CimdDocumentGoneException.class);
            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/down.json"))))
                    .isInstanceOf(CimdFetchException.class)
                    .isNotInstanceOf(CimdDocumentGoneException.class);
        }
    }

    @Test
    void fetch_statusNotOk_throws() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveStatus("/client.json", 404);

            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/client.json"))))
                    .isInstanceOf(CimdFetchException.class);
        }
    }

    @Test
    void fetch_redirect_throwsWithoutFollowing() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveRedirect("/client.json", server.url("/target.json"));
            server.serveJson("/target.json", "{}");

            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/client.json"))))
                    .isInstanceOf(CimdFetchException.class);
            assertThat(server.requestCount("/target.json")).isZero();
        }
    }

    @Test
    void fetch_bodyAtMaxSize_returnsWhole() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveBytes("/client.json", "a".repeat(CimdDocumentFetcher.MAX_DOCUMENT_BYTES).getBytes(UTF_8));

            assertThat(fetcher.fetch(URI.create(server.url("/client.json"))))
                    .hasSize(CimdDocumentFetcher.MAX_DOCUMENT_BYTES);
        }
    }

    @Test
    void fetch_bodyOneByteOverMaxSize_throws() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveBytes("/client.json", "a".repeat(CimdDocumentFetcher.MAX_DOCUMENT_BYTES + 1).getBytes(UTF_8));

            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/client.json"))))
                    .isInstanceOf(CimdFetchException.class);
        }
    }

    @Test
    void fetch_slowServer_throwsWithinDeadline() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), TIMEOUT)) {
            server.serveSlowJson("/client.json", Duration.ofSeconds(3), "{}");
            URI uri = URI.create(server.url("/client.json"));

            long started = System.nanoTime();
            assertThatThrownBy(() -> fetcher.fetch(uri)).isInstanceOf(CimdFetchException.class);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - started).toMillis();

            assertThat(elapsedMillis).isLessThan(2500);
        }
    }

    @Test
    void fetch_loopbackBlockedByPolicy_throwsWithoutRequest() throws Exception {
        try (CimdStubServer server = new CimdStubServer();
             CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(false), TIMEOUT)) {
            server.serveJson("/client.json", "{}");

            assertThatThrownBy(() -> fetcher.fetch(URI.create(server.url("/client.json"))))
                    .isInstanceOf(CimdFetchException.class);
            assertThat(server.requestCount("/client.json")).isZero();
        }
    }

    @Test
    void fetch_privateAddressBlockedByPolicy_throwsWithinTwoSeconds() throws Exception {
        try (CimdDocumentFetcher fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(false), TIMEOUT)) {
            URI uri = URI.create("http://10.0.0.1/client.json");

            long started = System.nanoTime();
            assertThatThrownBy(() -> fetcher.fetch(uri)).isInstanceOf(CimdFetchException.class);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - started).toMillis();

            assertThat(elapsedMillis).isLessThan(2000);
        }
    }
}
