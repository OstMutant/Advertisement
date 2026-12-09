package org.ost.auth.server.cimd;

import lombok.NonNull;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.util.Timeout;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Reads a client metadata document: no redirects, no cookies, no compression, bounded time, size and concurrency, and only addresses the policy allows. */
public class CimdDocumentFetcher implements AutoCloseable {

    public static final int MAX_DOCUMENT_BYTES = 64 * 1024;
    public static final int MAX_CONCURRENT_FETCHES = 8;

    private static final int DEADLINE_FACTOR = 2;

    private final CloseableHttpClient httpClient;
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cimd-fetch-watchdog");
        thread.setDaemon(true);
        return thread;
    });
    private final Duration deadline;
    private final Semaphore permits = new Semaphore(MAX_CONCURRENT_FETCHES);

    public CimdDocumentFetcher(@NonNull CimdAddressPolicy addressPolicy, @NonNull Duration timeout) {
        Timeout limit = Timeout.ofMilliseconds(timeout.toMillis());
        // A pool smaller than the permits would make a fetch wait for a connection and look unreachable.
        PoolingHttpClientConnectionManager connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new CimdDnsResolver(addressPolicy))
                .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(limit).setSocketTimeout(limit).build())
                .setMaxConnPerRoute(MAX_CONCURRENT_FETCHES)
                .setMaxConnTotal(MAX_CONCURRENT_FETCHES)
                .build();
        this.httpClient = HttpClients.custom()
                .setConnectionManager(connections)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setRedirectsEnabled(false)
                        .setConnectionRequestTimeout(limit)
                        .setResponseTimeout(limit)
                        .build())
                .disableRedirectHandling()
                .disableCookieManagement()
                .disableContentCompression()
                .disableAutomaticRetries()
                .build();
        this.deadline = timeout.multipliedBy(DEADLINE_FACTOR);
    }

    /** Returns the body of a 200 answer; every other outcome is a {@link CimdFetchException}, a 404 or 410 the {@link CimdDocumentGoneException}. */
    public byte[] fetch(@NonNull URI uri) {
        if (!permits.tryAcquire()) {
            throw new CimdBusyException("Too many client metadata documents are being fetched");
        }
        HttpGet request = new HttpGet(uri);
        request.setHeader(HttpHeaders.ACCEPT, "application/json");
        ScheduledFuture<?> cancellation = watchdog.schedule(request::cancel, deadline.toMillis(), TimeUnit.MILLISECONDS);
        try {
            return httpClient.execute(request, CimdDocumentFetcher::readBody);
        } catch (IOException e) {
            throw new CimdFetchException("The client metadata document could not be read", e);
        } finally {
            cancellation.cancel(false);
            permits.release();
        }
    }

    @Override
    public void close() throws IOException {
        watchdog.shutdownNow();
        httpClient.close();
    }

    private static byte[] readBody(ClassicHttpResponse response) throws IOException {
        if (response.getCode() == HttpStatus.SC_NOT_FOUND || response.getCode() == HttpStatus.SC_GONE) {
            throw new CimdDocumentGoneException("The client metadata document answered with status " + response.getCode());
        }
        if (response.getCode() != HttpStatus.SC_OK) {
            throw new CimdFetchException("The client metadata document answered with status " + response.getCode());
        }
        HttpEntity entity = response.getEntity();
        if (entity == null || entity.getContentLength() > MAX_DOCUMENT_BYTES) {
            throw new CimdFetchException("The client metadata document is missing or too large");
        }
        try (InputStream content = entity.getContent()) {
            byte[] body = content.readNBytes(MAX_DOCUMENT_BYTES + 1);
            if (body.length > MAX_DOCUMENT_BYTES) {
                throw new CimdFetchException("The client metadata document is too large");
            }
            return body;
        }
    }
}
