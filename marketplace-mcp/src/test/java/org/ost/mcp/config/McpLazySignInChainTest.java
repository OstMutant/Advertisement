package org.ost.mcp.config;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.mcptest.McpPassProbeConfig;
import org.ost.mcptest.TestPassIssuer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.iterableWithSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the real {@link McpSecurityConfig} chain with an issuer set and decides anonymous JSON-RPC bodies: a public operation passes, everything that could run another tool is asked to sign in. */
@SpringJUnitWebConfig(McpPassProbeConfig.class)
class McpLazySignInChainTest {

    private static final String CHALLENGE = "Bearer resource_metadata=\"" + TestPassIssuer.ISSUER
            + "/.well-known/oauth-protected-resource/mcp\", scope=\"marketplace.own\"";
    private static final String READ = call("listTaxons");
    private static final String WRITE = call("createAdvertisement");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private McpPassProbeConfig.ProbeController probe;

    private MockMvc mockMvc;

    private final TestPassIssuer issuer = TestPassIssuer.shared();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
    }

    static Stream<Arguments> anonymousBodies() {
        return Stream.of(
                Arguments.of("public read", READ, 200),
                Arguments.of("write", WRITE, 401),
                Arguments.of("unknown tool", call("noSuchTool"), 401),
                Arguments.of("tool name missing", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{}}", 401),
                Arguments.of("params missing", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\"}", 401),
                Arguments.of("numeric tool name", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":7}}", 401),
                Arguments.of("method not a string", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":[\"tools/call\"],\"params\":{\"name\":\"createAdvertisement\"}}", 401),
                Arguments.of("duplicate names, read first", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                        + "\"params\":{\"name\":\"listTaxons\",\"name\":\"createAdvertisement\"}}", 401),
                Arguments.of("duplicate names, write first", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                        + "\"params\":{\"name\":\"createAdvertisement\",\"name\":\"listTaxons\"}}", 401),
                Arguments.of("duplicate methods", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\",\"method\":\"tools/call\","
                        + "\"params\":{\"name\":\"createAdvertisement\"}}", 401),
                Arguments.of("malformed json", "{\"jsonrpc\":\"2.0\",\"method\":\"tools/call\",", 200),
                Arguments.of("empty body", "", 200),
                Arguments.of("root string", "\"tools/call\"", 200),
                Arguments.of("batch with a write", "[" + READ + "," + WRITE + "]", 401),
                Arguments.of("batch of reads", "[" + READ + "," + message("ping") + "]", 200),
                Arguments.of("initialize", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\","
                        + "\"capabilities\":{},\"clientInfo\":{\"name\":\"probe\",\"version\":\"1\"}}}", 200),
                Arguments.of("tools/list", message("tools/list"), 200),
                Arguments.of("ping", message("ping"), 200),
                Arguments.of("notification", "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", 200));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("anonymousBodies")
    void anonymousBody_isDecidedByWhatItCalls(String label, String body, int expected) throws Exception {
        int before = probe.posts();

        mockMvc.perform(json(post("/mcp"), body)).andExpect(status().is(expected));

        assertThat(probe.posts()).as(label).isEqualTo(expected == 200 ? before + 1 : before);
    }

    @Test
    void anonymousWrite_getsTheChallengeWithMetadataAndScope() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", CHALLENGE));
    }

    @Test
    void publicRead_reachesTheServerWithTheIdenticalBody() throws Exception {
        String body = "{ \"jsonrpc\" : \"2.0\", \"id\" : 9, \"method\" : \"tools/call\", \"params\" : { \"name\" : \"listTaxons\", "
                + "\"arguments\" : { \"locale\" : \"uk\" } } }";

        mockMvc.perform(json(post("/mcp"), body)).andExpect(status().isOk());

        assertThat(probe.lastBody()).isEqualTo(body);
    }

    @Test
    void bodyOverTheLimit_isChallengedAndNeverReachesTheServer() throws Exception {
        String body = READ + " ".repeat(McpLazySignInFilter.BODY_LIMIT);
        int before = probe.posts();

        mockMvc.perform(json(post("/mcp"), body))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", CHALLENGE));

        assertThat(probe.posts()).isEqualTo(before);
    }

    @Test
    void bodyAtTheLimit_isDecided() throws Exception {
        String body = READ + " ".repeat(McpLazySignInFilter.BODY_LIMIT - READ.length());

        mockMvc.perform(json(post("/mcp"), body)).andExpect(status().isOk());
    }

    @Test
    void getAndDelete_passUntouched() throws Exception {
        mockMvc.perform(get("/mcp")).andExpect(status().isOk());
        mockMvc.perform(delete("/mcp")).andExpect(status().isOk());
    }

    @Test
    void writeWithBasicCredentials_isNotChallenged() throws Exception {
        String basic = Base64.getEncoder().encodeToString("user@example.test:secret".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(json(post("/mcp"), WRITE).header("Authorization", "Basic " + basic)).andExpect(status().isOk());
    }

    @Test
    void writeWithApiKey_isNotChallenged() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE).header("Authorization", "Bearer abcDEF123_-key")).andExpect(status().isOk());
    }

    @Test
    void writeWithValidPass_isNotChallenged() throws Exception {
        String pass = issuer.sign(issuer.claims().build());

        mockMvc.perform(json(post("/mcp"), WRITE).header("Authorization", "Bearer " + pass)).andExpect(status().isOk());
    }

    @Test
    void writeWithInvalidPass_isRefusedOnceByThePassCheck() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE).header("Authorization", "Bearer not.a.pass"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().stringValues("WWW-Authenticate", iterableWithSize(1)))
                .andExpect(header().string("WWW-Authenticate", containsString("error=\"invalid_token\"")))
                .andExpect(header().string("WWW-Authenticate", containsString("scope=\"marketplace.own\"")));
    }

    @Test
    void methodHeaderMismatch_isABadRequest() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE).header("Mcp-Method", "tools/list"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.jsonrpc").value("2.0"))
                .andExpect(jsonPath("$.error.code").value(-32600));
    }

    @Test
    void nameHeaderOfAPublicReadOnAWriteBody_isABadRequest() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE).header("Mcp-Method", "tools/call").header("Mcp-Name", "listTaxons"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void methodHeaderOnABatch_isABadRequest() throws Exception {
        mockMvc.perform(json(post("/mcp"), "[" + READ + "]").header("Mcp-Method", "tools/call"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void matchingHeadersOnAWrite_areChallengedByTheBody() throws Exception {
        mockMvc.perform(json(post("/mcp"), WRITE).header("Mcp-Method", "tools/call").header("Mcp-Name", "createAdvertisement"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", CHALLENGE));
    }

    @Test
    void matchingHeadersOnAPublicRead_pass() throws Exception {
        mockMvc.perform(json(post("/mcp"), READ).header("Mcp-Method", "tools/call").header("Mcp-Name", "listTaxons"))
                .andExpect(status().isOk());
    }

    @Test
    void nameHeaderOnAnotherMethod_isIgnored() throws Exception {
        mockMvc.perform(json(post("/mcp"), message("tools/list")).header("Mcp-Method", "tools/list").header("Mcp-Name", "anything"))
                .andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String call(String tool) {
        return "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool + "\",\"arguments\":{}}}";
    }

    private static String message(String method) {
        return "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"" + method + "\"}";
    }
}
