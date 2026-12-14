package org.ost.integrationtests.support;

import lombok.Getter;
import lombok.NonNull;
import lombok.experimental.Accessors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** An MCP client for tests: speaks JSON-RPC over real HTTP to the {@code /mcp} endpoint of a running server and keeps the session the handshake gave. */
public final class McpTestClient {

    private static final String PROTOCOL_VERSION = "2025-11-25";
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final HttpClient http = HttpClient.newHttpClient();
    private final URI endpoint;

    @Getter
    @Accessors(fluent = true)
    private String sessionId;
    private int requestId;

    public McpTestClient(@NonNull String baseUrl) {
        this.endpoint = URI.create(baseUrl + "/mcp");
    }

    /** Runs the anonymous handshake and keeps the session id, which stays null on a server without sessions. */
    public void initialize() throws IOException, InterruptedException {
        HttpResponse<String> init = post(initializeRequest(), null);
        assertThat(init.statusCode()).isEqualTo(200);
        sessionId = init.headers().firstValue("Mcp-Session-Id").orElse(null);
        assertThat(post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", null).statusCode()).isEqualTo(202);
    }

    /** Sends an initialize request that names an origin and belongs to no session. */
    public HttpResponse<String> initializeFrom(@NonNull String origin) throws IOException, InterruptedException {
        return send(message(initializeRequest()).header("Origin", origin));
    }

    /** The next JSON-RPC request body for a method and its parameters. */
    public String request(@NonNull String method, @NonNull String params) {
        return "{\"jsonrpc\":\"2.0\",\"id\":%d,\"method\":\"%s\",\"params\":%s}".formatted(++requestId, method, params);
    }

    /** Posts a message in the current session; a null authorization sends the request anonymously. */
    public HttpResponse<String> post(@NonNull String body, String authorization) throws IOException, InterruptedException {
        HttpRequest.Builder builder = message(body);
        if (sessionId != null) {
            builder.header("Mcp-Session-Id", sessionId).header("MCP-Protocol-Version", PROTOCOL_VERSION);
        }
        if (authorization != null) {
            builder.header("Authorization", authorization);
        }
        return send(builder);
    }

    /** Calls a tool, requires the HTTP call to succeed and returns the JSON-RPC result. */
    public JsonNode callTool(@NonNull String name, @NonNull String arguments, String authorization) throws IOException, InterruptedException {
        HttpResponse<String> response = post(request("tools/call", "{\"name\":\"%s\",\"arguments\":%s}".formatted(name, arguments)), authorization);
        assertThat(response.statusCode()).isEqualTo(200);
        return result(response);
    }

    /** The {@code result} of a JSON-RPC answer, sent either as plain JSON or as a server-sent event. */
    public JsonNode result(@NonNull HttpResponse<String> response) {
        String body = response.body();
        String json = body.lines().filter(line -> line.startsWith("data:")).map(line -> line.substring(5).trim()).findFirst().orElse(body);
        return MAPPER.readTree(json).path("result");
    }

    private String initializeRequest() {
        return request("initialize", """
                {"protocolVersion":"%s","capabilities":{},"clientInfo":{"name":"it","version":"1"}}""".formatted(PROTOCOL_VERSION));
    }

    private HttpRequest.Builder message(String body) {
        return HttpRequest.newBuilder(endpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json,text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws IOException, InterruptedException {
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
