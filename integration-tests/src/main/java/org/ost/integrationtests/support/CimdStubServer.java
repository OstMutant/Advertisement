package org.ost.integrationtests.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** A loopback HTTP server that serves client metadata documents (or misbehaves on purpose) and counts the requests each path received. */
public final class CimdStubServer implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, AtomicInteger> requests = new ConcurrentHashMap<>();

    public CimdStubServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    /** The absolute address of a path on this server, such as {@code http://127.0.0.1:41234/client.json}. */
    public String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    public void serveJson(String path, String json) {
        serveBytes(path, json.getBytes(StandardCharsets.UTF_8));
    }

    public void serveBytes(String path, byte[] body) {
        serve(path, exchange -> respond(exchange, 200, body));
    }

    public void serveStatus(String path, int status) {
        serve(path, exchange -> respond(exchange, status, new byte[0]));
    }

    public void serveRedirect(String path, String location) {
        serve(path, exchange -> {
            exchange.getResponseHeaders().add("Location", location);
            respond(exchange, 302, new byte[0]);
        });
    }

    /** Answers 200 with the document only after the delay. */
    public void serveSlowJson(String path, Duration delay, String json) {
        serve(path, exchange -> {
            try {
                Thread.sleep(delay.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, json.getBytes(StandardCharsets.UTF_8));
        });
    }

    /** Answers 200 with the document only once the expected number of requests has arrived, so callers kept waiting elsewhere leave everyone unanswered. */
    public void serveJsonOnceAllArrived(String path, int expected, String json) {
        CountDownLatch arrivals = new CountDownLatch(expected);
        serve(path, exchange -> {
            arrivals.countDown();
            try {
                if (arrivals.await(10, TimeUnit.SECONDS)) {
                    respond(exchange, 200, json.getBytes(StandardCharsets.UTF_8));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    public int requestCount(String path) {
        return requests.getOrDefault(path, new AtomicInteger()).get();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void serve(String path, HttpHandler handler) {
        try {
            server.removeContext(path);
        } catch (IllegalArgumentException e) {
            // nothing was served at this path yet
        }
        server.createContext(path, exchange -> {
            requests.computeIfAbsent(path, key -> new AtomicInteger()).incrementAndGet();
            handler.handle(exchange);
        });
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
        exchange.close();
    }
}
