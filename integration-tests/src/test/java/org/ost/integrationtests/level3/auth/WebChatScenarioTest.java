package org.ost.integrationtests.level3.auth;

import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ost.integrationtests.support.McpTestClient;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.mcp.config.McpAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerAnnotationScannerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** An assistant's whole path with the real sign-in server, {@code /mcp} and REST in one context: it reads anonymously, finds the sign-in server from the refusal of its first write, signs the person in, writes, recovers from a validation error, and goes on writing after a restart. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ImportAutoConfiguration({
        McpAutoConfiguration.class,
        RestClientAutoConfiguration.class,
        McpServerJsonMapperAutoConfiguration.class,
        McpServerAnnotationScannerAutoConfiguration.class,
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
@TestPropertySource(properties = {
        "spring.ai.mcp.server.name=marketplace",
        "spring.ai.mcp.server.version=0.0.1",
        "spring.ai.mcp.server.type=SYNC",
        "spring.ai.mcp.server.protocol=STREAMABLE",
        "spring.ai.mcp.server.streamable-http.mcp-endpoint=/mcp"
})
class WebChatScenarioTest extends AbstractAuthorizationServerTest {

    private static final String MCP = BASE + "/mcp";
    private static final Pattern RESOURCE_METADATA = Pattern.compile("resource_metadata=\"([^\"]+)\"");
    private static final String NEW_PROFILE = "{\"kind\":\"MASTER\",\"about\":\"Made by an assistant\"}";

    private static long signedInUserId;
    private static String signedInSubject;
    private static String clientId;
    private static String refreshToken;

    @DynamicPropertySource
    static void mcpSettings(DynamicPropertyRegistry registry) {
        registry.add("marketplace.mcp.rest-base-url", () -> BASE);
    }

    @Test
    @Order(1)
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void assistantReadsSignsInAtItsFirstWriteAndRecoversFromAValidationError() throws Exception {
        TestDataCleaner.cleanAll(jdbcClient);
        registerTheUser();
        signedInUserId = userId;
        signedInSubject = subject;
        McpTestClient mcp = openMcpSession();

        assertThat(mcp.callTool("listTaxons", "{}", null).path("isError").asBoolean()).isFalse();

        discoverTheSignInServer(mcp.post(mcp.request("tools/call",
                "{\"name\":\"createProviderProfile\",\"arguments\":" + NEW_PROFILE + "}"), null));

        clientId = registerClient();
        login();
        JsonNode tokens = authorizeAndExchange(clientId, MCP);
        String bearer = bearer(tokens);

        JsonNode profile = mcp.callTool("createProviderProfile", NEW_PROFILE, bearer);
        assertCreated(profile);
        assertThat(actorOf("SELECT actor_id FROM provider_profile WHERE id = :id", profile)).isEqualTo(signedInUserId);

        JsonNode refused = mcp.callTool("createAdvertisement", newAdvertisement(""), bearer);
        assertThat(refused.path("isError").asBoolean()).isTrue();
        assertThat(refused.path("content").path(0).path("text").asString()).startsWith("HTTP 400").contains("title");

        JsonNode advertisement = mcp.callTool("createAdvertisement", newAdvertisement("Corrected title"), bearer);
        assertCreated(advertisement);
        assertThat(actorOf("SELECT created_by FROM advertisement WHERE id = :id", advertisement)).isEqualTo(signedInUserId);

        JsonNode renewed = renew(refreshToken(tokens));
        refreshToken = refreshToken(renewed);
        JsonNode me = mcp.callTool("getMe", "{}", bearer(renewed));
        assertThat(me.path("structuredContent").path("item").path("id").asLong()).isEqualTo(signedInUserId);
    }

    @Test
    @Order(2)
    void afterARestartTheAssistantRenewsItsPassAndGoesOnWriting() throws Exception {
        openCookieJar();
        McpTestClient mcp = openMcpSession();

        assertCreated(mcp.callTool("createAdvertisement", newAdvertisement("Written after the restart"), bearer(renew(refreshToken))));
    }

    @Test
    @Order(3)
    void assistantThatNamesNoScopeIsAskedForAndGrantedTheOwnContentScope() throws Exception {
        openCookieJar();
        subject = signedInSubject;
        login();
        String newClient = registerClient();
        Pkce pkce = pkce();

        String consent = redirectOf(get(authorizeUrlWithoutScope(newClient, pkce)));
        assertThat(URI.create(consent).getPath()).isEqualTo("/oauth2/consent");
        assertThat(queryParameter(consent, "scope")).isEqualTo(SCOPE);

        String granted = redirectOf(postForm(BASE + "/oauth2/authorize",
                Map.of("client_id", newClient, "state", queryParameter(consent, "state"), "scope", SCOPE)));
        JsonNode first = exchange(newClient, granted, pkce);
        assertThat(first.path("scope").asString()).isEqualTo(SCOPE);
        assertCreated(openMcpSession().callTool("createAdvertisement", newAdvertisement("Written with the default scope"), bearer(first)));

        Pkce again = pkce();
        JsonNode second = exchange(newClient, redirectOf(get(authorizeUrlWithoutScope(newClient, again))), again);
        assertThat(second.path("scope").asString()).isEqualTo(SCOPE);
    }

    @Test
    @Order(4)
    void passWithoutTheOwnContentScopeReadsButCannotWrite() throws Exception {
        openCookieJar();
        subject = signedInSubject;
        login();
        String bearer = "Bearer " + withoutScope(authorizeAndExchange(registerClient(), MCP).path("access_token").asString());
        McpTestClient mcp = openMcpSession();

        JsonNode me = mcp.callTool("getMe", "{}", bearer);
        assertThat(me.path("structuredContent").path("item").path("id").asLong()).isEqualTo(signedInUserId);

        JsonNode refused = mcp.callTool("createAdvertisement", newAdvertisement("Never written"), bearer);
        assertThat(refused.path("isError").asBoolean()).isTrue();
        assertThat(refused.path("content").path(0).path("text").asString()).startsWith("HTTP 403");
    }

    private McpTestClient openMcpSession() throws Exception {
        McpTestClient mcp = new McpTestClient(BASE);
        mcp.initialize();
        return mcp;
    }

    // Follows the refusal the way a client does: the resource metadata names the server, whose metadata names the addresses the flow uses.
    private void discoverTheSignInServer(HttpResponse<String> refusal) throws Exception {
        assertThat(refusal.statusCode()).isEqualTo(401);
        Matcher challenge = RESOURCE_METADATA.matcher(refusal.headers().firstValue("WWW-Authenticate").orElseThrow());
        assertThat(challenge.find()).isTrue();

        JsonNode resource = MAPPER.readTree(get(challenge.group(1)).body());
        assertThat(resource.path("resource").asString()).isEqualTo(MCP);
        String issuer = resource.path("authorization_servers").path(0).asString();

        JsonNode server = MAPPER.readTree(get(issuer + "/.well-known/oauth-authorization-server").body());
        assertThat(server.path("registration_endpoint").asString()).isEqualTo(BASE + "/oauth2/register");
        assertThat(server.path("authorization_endpoint").asString()).isEqualTo(BASE + "/oauth2/authorize");
        assertThat(server.path("token_endpoint").asString()).isEqualTo(BASE + "/oauth2/token");
    }

    // The server issues no pass without the scope any more, so one is made from a real pass and signed with the server's key.
    private static String withoutScope(String pass) throws Exception {
        SignedJWT issued = SignedJWT.parse(pass);
        SignedJWT scopeless = new SignedJWT(issued.getHeader(),
                new JWTClaimsSet.Builder(issued.getJWTClaimsSet()).claim("scope", null).build());
        scopeless.sign(new RSASSASigner(KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(SIGNING_KEY)))));
        return scopeless.serialize();
    }

    private static String redirectOf(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }

    private JsonNode exchange(String client, String codeLocation, Pkce pkce) throws Exception {
        assertThat(codeLocation).startsWith(REDIRECT_URI);
        HttpResponse<String> token = postForm(BASE + "/oauth2/token", Map.of(
                "grant_type", "authorization_code",
                "code", queryParameter(codeLocation, "code"),
                "redirect_uri", REDIRECT_URI,
                "client_id", client,
                "code_verifier", pkce.verifier()));
        assertThat(token.statusCode()).isEqualTo(200);
        return MAPPER.readTree(token.body());
    }

    private static String authorizeUrlWithoutScope(String client, Pkce pkce) {
        return BASE + "/oauth2/authorize?response_type=code&client_id=" + encode(client)
                + "&redirect_uri=" + encode(REDIRECT_URI) + "&state=scenario-state&code_challenge=" + pkce.challenge()
                + "&code_challenge_method=S256&resource=" + encode(MCP);
    }

    private JsonNode renew(String token) throws Exception {
        HttpResponse<String> response = refresh(clientId, token);
        assertThat(response.statusCode()).isEqualTo(200);
        return MAPPER.readTree(response.body());
    }

    private long actorOf(String query, JsonNode created) {
        return jdbcClient.sql(query)
                .param("id", created.path("structuredContent").path("item").path("id").asLong())
                .query(Long.class)
                .single();
    }

    private static void assertCreated(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(result.path("structuredContent").path("status").asInt()).isEqualTo(201);
    }

    private static String newAdvertisement(String title) {
        return "{\"title\":\"%s\",\"description\":\"Made by an assistant\",\"adKind\":\"OFFER\"}".formatted(title);
    }

    private static String bearer(JsonNode tokens) {
        return "Bearer " + tokens.path("access_token").asString();
    }

    private static String refreshToken(JsonNode tokens) {
        return tokens.path("refresh_token").asString();
    }
}
