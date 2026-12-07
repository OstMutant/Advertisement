package org.ost.mcp.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Asks an anonymous caller of {@code POST /mcp} to sign in when its JSON-RPC body calls a tool that is not a public operation, has a method that
 * is not a string, has duplicate keys or is larger than 64 KiB; a request with any {@code Authorization} header is never read here, and every other body is replayed unchanged.
 */
@RequiredArgsConstructor
public class McpLazySignInFilter extends OncePerRequestFilter {

    static final int BODY_LIMIT = 64 * 1024;
    static final String METHOD_HEADER = "Mcp-Method";
    static final String NAME_HEADER = "Mcp-Name";

    private static final String TOOLS_CALL = "tools/call";
    private static final RequestMatcher POST_MCP = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/mcp");
    private static final JsonMapper STRICT = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private static final JsonMapper LENIENT = JsonMapper.builder().build();
    private static final byte[] MISMATCH_BODY = ("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32600,"
            + "\"message\":\"The Mcp-Method or Mcp-Name header does not match the body\"}}").getBytes(StandardCharsets.UTF_8);

    private final McpPublicOperations publicOperations;
    private final AuthenticationEntryPoint challenge;

    /** Skips every request except an anonymous {@code POST /mcp}. */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return request.getHeader(HttpHeaders.AUTHORIZATION) != null || !POST_MCP.matches(request);
    }

    /** Challenges an oversized body without reading past the limit, otherwise reads it once and decides on it. */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        if (request.getContentLengthLong() > BODY_LIMIT) {
            askToSignIn(request, response);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(BODY_LIMIT + 1);
        if (body.length > BODY_LIMIT) {
            askToSignIn(request, response);
            return;
        }
        decide(new ReplayedBodyRequest(request, body), response, chain, body);
    }

    /** Passes a body the MCP server cannot parse either, challenges duplicate keys, answers 400 on a header mismatch, else classifies the calls. */
    private void decide(HttpServletRequest request, HttpServletResponse response, FilterChain chain, byte[] body)
            throws ServletException, IOException {
        Optional<JsonNode> root = parse(STRICT, body);
        if (root.isEmpty()) {
            if (parse(LENIENT, body).isPresent()) {
                askToSignIn(request, response);
            } else {
                chain.doFilter(request, response);
            }
            return;
        }
        if (!headersMatch(request, root.get())) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getOutputStream().write(MISMATCH_BODY);
            return;
        }
        if (needsSignIn(root.get())) {
            askToSignIn(request, response);
        } else {
            chain.doFilter(request, response);
        }
    }

    private void askToSignIn(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        challenge.commence(request, response, new InsufficientAuthenticationException("Signing in is required for this tool"));
    }

    /** A batch needs sign-in when any of its messages does. */
    private boolean needsSignIn(JsonNode root) {
        return root.isArray() ? root.valueStream().anyMatch(this::callsNonPublicTool) : callsNonPublicTool(root);
    }

    /** True for a {@code tools/call} whose tool name is not a known public operation, and for a message whose method is not a string. */
    private boolean callsNonPublicTool(JsonNode message) {
        JsonNode method = message.path("method");
        if (!message.isObject() || method.isMissingNode()) {
            return false;
        }
        if (!method.isString()) {
            return true;
        }
        JsonNode name = toolName(message);
        return TOOLS_CALL.equals(method.asString()) && !(name.isString() && publicOperations.isPublic(name.asString()));
    }

    /** Compares {@code Mcp-Method} with the body's method and, for a {@code tools/call}, {@code Mcp-Name} with its tool name. */
    private static boolean headersMatch(HttpServletRequest request, JsonNode root) {
        JsonNode method = root.path("method");
        boolean methodMatches = sameString(request.getHeader(METHOD_HEADER), method);
        boolean toolCall = method.isString() && TOOLS_CALL.equals(method.asString());
        return methodMatches && (!toolCall || sameString(request.getHeader(NAME_HEADER), toolName(root)));
    }

    private static boolean sameString(String header, JsonNode value) {
        return header == null || (value.isString() && header.equals(value.asString()));
    }

    private static JsonNode toolName(JsonNode message) {
        return message.path("params").path("name");
    }

    private static Optional<JsonNode> parse(JsonMapper mapper, byte[] body) {
        try {
            return Optional.ofNullable(mapper.readTree(body));
        } catch (JacksonException unreadable) {
            return Optional.empty();
        }
    }

    /** The request with its already read body offered again to the next filters and the MCP server. */
    private static final class ReplayedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        ReplayedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ReplayedInputStream(new ByteArrayInputStream(body));
        }

        @Override
        public BufferedReader getReader() {
            Charset charset = Optional.ofNullable(getCharacterEncoding()).map(Charset::forName).orElse(StandardCharsets.UTF_8);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }

    /** A servlet stream over an in-memory body. */
    @RequiredArgsConstructor
    private static final class ReplayedInputStream extends ServletInputStream {

        private final ByteArrayInputStream bytes;

        @Override
        public int read() {
            return bytes.read();
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            return bytes.read(buffer, offset, length);
        }

        @Override
        public boolean isFinished() {
            return bytes.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        /** Reports the whole body as available and read at once, since it is already in memory. */
        @Override
        public void setReadListener(@NonNull ReadListener listener) {
            try {
                listener.onDataAvailable();
                listener.onAllDataRead();
            } catch (IOException failure) {
                listener.onError(failure);
            }
        }
    }
}
