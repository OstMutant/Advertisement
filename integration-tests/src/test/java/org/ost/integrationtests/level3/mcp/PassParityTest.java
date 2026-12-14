package org.ost.integrationtests.level3.mcp;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The REST pass check and the {@code /mcp} pass check of one running application get the same passes and must accept and refuse as the table says; they differ only in the audiences they take. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STREAMABLE")
@ImportAutoConfiguration({
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
class PassParityTest extends AbstractMcpEndToEndTest {

    private static final PassIssuerStub PASSES = new PassIssuerStub();
    private static final String OTHER_ISSUER = "https://other.example.test";
    private static final String OTHER_AUDIENCE = "https://other.example.test/api";

    /** How a pass is signed; each variant knows how, so no consumer branches on it. */
    private enum Signing {
        OWN_KEY { String sign(JWTClaimsSet claims) throws JOSEException { return PASSES.sign(claims); } },
        ANOTHER_KEY { String sign(JWTClaimsSet claims) throws JOSEException { return PassIssuerStub.signed(PassIssuerStub.newKey("test-key"), JWSAlgorithm.RS256, claims); } },
        RS384 { String sign(JWTClaimsSet claims) throws JOSEException { return PassIssuerStub.signed(PASSES.signingKey(), JWSAlgorithm.RS384, claims); } },
        UNSIGNED { String sign(JWTClaimsSet claims) { return new PlainJWT(claims).serialize(); } };

        abstract String sign(JWTClaimsSet claims) throws JOSEException;
    }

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

    private static Arguments row(String name, Signing signing, Consumer<JWTClaimsSet.Builder> claims, boolean restAccepts, boolean mcpAccepts) {
        return Arguments.of(name, signing, claims, restAccepts, mcpAccepts);
    }

    private static Consumer<JWTClaimsSet.Builder> claims(Consumer<JWTClaimsSet.Builder> change) {
        return change;
    }

    static Stream<Arguments> passes() {
        return Stream.of(
                row("audience of the API", Signing.OWN_KEY, claims(c -> c.audience(PassIssuerStub.API_AUDIENCE)), true, false),
                row("audience of /mcp", Signing.OWN_KEY, claims(c -> c.audience(PassIssuerStub.MCP_AUDIENCE)), true, true),
                row("both audiences", Signing.OWN_KEY, claims(c -> c.audience(List.of(PassIssuerStub.API_AUDIENCE, PassIssuerStub.MCP_AUDIENCE))), true, true),
                row("audience missing", Signing.OWN_KEY, claims(c -> c.audience((List<String>) null)), false, false),
                row("audience of another service", Signing.OWN_KEY, claims(c -> c.audience(OTHER_AUDIENCE)), false, false),
                row("expired", Signing.OWN_KEY, claims(c -> c.expirationTime(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))), false, false),
                row("expiry missing", Signing.OWN_KEY, claims(c -> c.expirationTime(null)), false, false),
                row("subject empty", Signing.OWN_KEY, claims(c -> c.subject("")), false, false),
                row("foreign issuer", Signing.OWN_KEY, claims(c -> c.issuer(OTHER_ISSUER)), false, false),
                row("bound to a key", Signing.OWN_KEY, claims(c -> c.claim("cnf", Map.of("jkt", "thumbprint"))), false, false),
                row("signed with another key", Signing.ANOTHER_KEY, claims(c -> { }), false, false),
                row("algorithm RS384", Signing.RS384, claims(c -> { }), false, false),
                row("unsigned", Signing.UNSIGNED, claims(c -> { }), false, false));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("passes")
    void bothChainsDecideAsTheTableSays(String name, Signing signing, Consumer<JWTClaimsSet.Builder> change,
                                        boolean restAccepts, boolean mcpAccepts) throws Exception {
        String pass = pass(signing, change);

        assertThat(restStatus(pass)).as("REST answer for: " + name).isEqualTo(restAccepts ? 200 : 401);
        assertThat(mcpStatus(pass)).as("/mcp answer for: " + name).isEqualTo(mcpAccepts ? 200 : 401);
    }

    @Test
    void unknownKeyIds_doNotEachFetchTheKeys_onEitherChain() throws Exception {
        String valid = pass(Signing.OWN_KEY, c -> c.audience(PassIssuerStub.MCP_AUDIENCE));
        restStatus(valid);
        mcpStatus(valid);
        int before = PASSES.keyRequests();

        for (int i = 0; i < 5; i++) {
            String unknown = PassIssuerStub.signed(PassIssuerStub.newKey("unknown-" + i), JWSAlgorithm.RS256, claims(c -> { }, PassIssuerStub.MCP_AUDIENCE));
            restStatus(unknown);
            mcpStatus(unknown);
        }

        assertThat(PASSES.keyRequests() - before).as("key requests for five unknown key ids on two chains").isLessThanOrEqualTo(2);
    }

    private String pass(Signing signing, Consumer<JWTClaimsSet.Builder> change) throws JOSEException {
        return signing.sign(claims(change, PassIssuerStub.MCP_AUDIENCE));
    }

    private JWTClaimsSet claims(Consumer<JWTClaimsSet.Builder> change, String defaultAudience) {
        JWTClaimsSet.Builder claims = PASSES.claims(actorIdentityService.subjectFor(PassIssuerStub.ISSUER, userId)).audience(defaultAudience);
        change.accept(claims);
        return claims.build();
    }

    private int restStatus(String pass) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/api/users/me"))
                .header("Authorization", "Bearer " + pass).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private int mcpStatus(String pass) throws IOException, InterruptedException {
        return mcp.post(mcp.request("tools/call", "{\"name\":\"getMe\",\"arguments\":{}}"), "Bearer " + pass).statusCode();
    }
}
