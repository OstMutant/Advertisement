package org.ost.integrationtests.level3.mcp;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.PassIssuerStub;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** The MCP end-to-end checks with an issuer set: the protected-resource metadata, the 401 challenge for a bad pass, a valid pass reaching a tool through REST, and the API key and anonymous paths unchanged. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STREAMABLE")
@ImportAutoConfiguration({
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
class McpPassAuthenticationTest extends AbstractMcpEndToEndTest {

    private static final PassIssuerStub PASSES = new PassIssuerStub();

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
    void metadataDocument_describesTheMcpResource() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + PORT + "/.well-known/oauth-protected-resource/mcp")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode metadata = MAPPER.readTree(response.body());
        assertThat(metadata.path("resource").asString()).isEqualTo(PassIssuerStub.MCP_AUDIENCE);
        assertThat(metadata.path("authorization_servers").get(0).asString()).isEqualTo(PassIssuerStub.ISSUER);
        assertThat(metadata.path("scopes_supported")).hasSize(1);
        assertThat(metadata.path("scopes_supported").get(0).asString()).isEqualTo(PassIssuerStub.OWN_SCOPE);
        assertThat(metadata.path("bearer_methods_supported")).hasSize(1);
        assertThat(metadata.path("bearer_methods_supported").get(0).asString()).isEqualTo("header");
        assertThat(metadata.path("tls_client_certificate_bound_access_tokens").asBoolean(true)).isFalse();
    }

    @Test
    void expiredPass_isAnswered401WithTheMetadataAddress() throws Exception {
        String pass = pass(claims -> claims.expirationTime(Date.from(Instant.now().minus(1, ChronoUnit.HOURS))));

        assertChallenged(toolCallWith(pass));
    }

    @Test
    void invalidPass_isAnswered401WithTheMetadataAddress() throws Exception {
        assertChallenged(toolCallWith("not.a.pass"));
    }

    @Test
    void passForAnotherAudience_isAnswered401() throws Exception {
        String pass = pass(claims -> claims.audience(PassIssuerStub.API_AUDIENCE));

        assertChallenged(toolCallWith(pass));
    }

    @Test
    void validPass_reachesAToolAndTheForwardedCallSucceeds() throws Exception {
        String pass = pass(claims -> { });

        JsonNode me = mcp.callTool("getMe", "{}", "Bearer " + pass);
        assertThat(me.path("isError").asBoolean()).isFalse();
        assertThat(me.path("structuredContent").path("item").path("id").asLong()).isEqualTo(userId);
        assertThat(mcp.callTool("listTaxons", "{}", "Bearer " + pass).path("isError").asBoolean()).isFalse();
    }

    private String pass(Consumer<JWTClaimsSet.Builder> change) throws JOSEException {
        JWTClaimsSet.Builder claims = PASSES.claims(actorIdentityService.subjectFor(PassIssuerStub.ISSUER, userId))
                .audience(PassIssuerStub.MCP_AUDIENCE);
        change.accept(claims);
        return PASSES.sign(claims.build());
    }

    private HttpResponse<String> toolCallWith(String pass) throws Exception {
        String body = mcp.request("tools/call", "{\"name\":\"listTaxons\",\"arguments\":{}}");
        return mcp.post(body, "Bearer " + pass);
    }

    private static void assertChallenged(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate").orElse(""))
                .contains("resource_metadata=\"" + PassIssuerStub.ISSUER + "/.well-known/oauth-protected-resource/mcp\"");
    }
}
