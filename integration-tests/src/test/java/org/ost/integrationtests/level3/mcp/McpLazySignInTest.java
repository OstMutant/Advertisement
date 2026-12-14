package org.ost.integrationtests.level3.mcp;

import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.mcp.config.McpPublicOperations;
import org.ost.orchestrator.services.ActorIdentityService;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The lazy sign-in end to end with an issuer set: the public set equals the operations without a security requirement in the live OpenAPI, an anonymous public operation runs, an anonymous secured write is challenged, and a write with an API key or a valid pass reaches REST. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STREAMABLE")
@ImportAutoConfiguration({
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
class McpLazySignInTest extends AbstractMcpEndToEndTest {

    private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post", "delete", "options", "head", "patch", "trace");
    private static final PassIssuerStub PASSES = new PassIssuerStub();
    private static final String METADATA = PassIssuerStub.ISSUER + "/.well-known/oauth-protected-resource/mcp";
    private static final String NEW_AD = "{\"title\":\"Signed-in ad\",\"description\":\"Made after signing in\",\"adKind\":\"OFFER\"}";

    @Autowired private McpPublicOperations publicOperations;
    @Autowired private ActorIdentityService actorIdentityService;

    @DynamicPropertySource
    static void passSettings(DynamicPropertyRegistry registry) {
        PASSES.registerSettings(registry);
    }

    @AfterAll
    static void stopKeyServer() {
        PASSES.stop();
    }

    @Override
    boolean keepsSessions() {
        return true;
    }

    @Test
    void getMe_withoutKey_isRefusedWith401() throws Exception {
        assertAnonymousGetMeIsChallenged();
    }

    @Test
    void publicOperations_equalTheOperationsWithoutSecurityOfTheLiveOpenApi() throws Exception {
        HttpResponse<String> docs = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/v3/api-docs")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        JsonNode openApi = MAPPER.readTree(docs.body());
        JsonNode globalSecurity = openApi.path("security");

        Set<String> unsecured = new HashSet<>();
        for (Map.Entry<String, JsonNode> pathItem : openApi.path("paths").properties()) {
            for (Map.Entry<String, JsonNode> entry : pathItem.getValue().properties()) {
                JsonNode operation = entry.getValue();
                JsonNode security = operation.has("security") ? operation.path("security") : globalSecurity;
                if (HTTP_METHODS.contains(entry.getKey()) && security.isEmpty()) {
                    unsecured.add(operation.path("operationId").asString());
                }
            }
        }

        assertThat(unsecured).isNotEmpty();
        assertThat(publicOperations.names()).isEqualTo(unsecured);
    }

    @Test
    void anonymousRead_runsEndToEnd() throws Exception {
        JsonNode result = mcp.callTool("listTaxons", "{}", null);

        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(result.path("structuredContent").has("items")).isTrue();
    }

    @Test
    void anonymousSecuredWrite_isAskedToSignIn() throws Exception {
        assertSignInRequested(mcp.post(mcp.request("tools/call", toolCall("createAdvertisement", NEW_AD)), null));
    }

    @Test
    void anonymousRegistration_reachesRest() throws Exception {
        String register = "{\"name\":\"Anonymous\",\"email\":\"anon-%d@example.com\",\"password\":\"password123\"}".formatted(System.nanoTime());

        JsonNode registered = mcp.callTool("registerUser", register, null);

        assertThat(registered.path("isError").asBoolean()).isFalse();
        assertThat(registered.path("structuredContent").path("status").asInt()).isEqualTo(201);
    }

    @Test
    void anonymousContactReveal_reachesRest() throws Exception {
        JsonNode result = mcp.callTool("revealAdvertisementContact", "{\"id\":999999999,\"channel\":\"PHONE\"}", null);

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(result.path("content").path(0).path("text").asString()).startsWith("HTTP 404");
    }

    @Test
    void writeWithApiKey_reachesRest() throws Exception {
        JsonNode created = mcp.callTool("createAdvertisement", NEW_AD, "Bearer " + rawKey);

        assertThat(created.path("isError").asBoolean()).isFalse();
        assertThat(created.path("structuredContent").path("status").asInt()).isEqualTo(201);
    }

    @Test
    void writeWithValidPass_reachesRest() throws Exception {
        JWTClaimsSet claims = PASSES.claims(actorIdentityService.subjectFor(PassIssuerStub.ISSUER, userId))
                .audience(PassIssuerStub.MCP_AUDIENCE).build();

        JsonNode created = mcp.callTool("createAdvertisement", NEW_AD, "Bearer " + PASSES.sign(claims));

        assertThat(created.path("isError").asBoolean()).isFalse();
        assertThat(created.path("structuredContent").path("status").asInt()).isEqualTo(201);
    }

    @Test
    void anonymousOversizedBody_isAskedToSignIn() throws Exception {
        String padded = mcp.request("tools/call", toolCall("listTaxons", "{}")) + " ".repeat(64 * 1024);

        assertSignInRequested(mcp.post(padded, null));
    }

    @Test
    void anonymousToolsList_stillWorks() throws Exception {
        HttpResponse<String> response = mcp.post(mcp.request("tools/list", "{}"), null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("listTaxons").contains("createAdvertisement");
    }

    private static String toolCall(String name, String arguments) {
        return "{\"name\":\"%s\",\"arguments\":%s}".formatted(name, arguments);
    }

    private static void assertSignInRequested(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate").orElse(""))
                .isEqualTo("Bearer resource_metadata=\"" + METADATA + "\", scope=\"" + PassIssuerStub.OWN_SCOPE + "\"");
    }
}
