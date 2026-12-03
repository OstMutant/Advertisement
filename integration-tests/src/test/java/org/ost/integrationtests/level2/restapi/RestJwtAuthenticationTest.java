package org.ost.integrationtests.level2.restapi;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.attachment.config.AttachmentAutoConfiguration;
import org.ost.audit.config.AuditAutoConfiguration;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.contact.config.ContactAutoConfiguration;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestSupport;
import org.ost.orchestrator.config.OrchestratorAutoConfiguration;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.promotion.config.PromotionAutoConfiguration;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.ost.restapi.config.RestApiAutoConfiguration;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.user.config.UserAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The real REST security chain with an issuer configured: signed passes, checked against a stub key address on loopback, work next to API keys. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        AuthAutoConfiguration.class,
        TaxonAutoConfiguration.class,
        AttachmentAutoConfiguration.class,
        AuditAutoConfiguration.class,
        AdvertisementAutoConfiguration.class,
        ProviderProfileAutoConfiguration.class,
        ContactAutoConfiguration.class,
        FeedbackAutoConfiguration.class,
        PromotionAutoConfiguration.class,
        OrchestratorAutoConfiguration.class,
        RestApiAutoConfiguration.class,
        RestApiTestSupport.class,
        RepositoryTestSupport.class
}, properties = {
        "marketplace.registration.max-per-hour=100000",
        "marketplace.rest-api.write-limit.max-requests=5",
        "spring.datasource.hikari.maximum-pool-size=2"
})
@RestApiTestAutoConfig
class RestJwtAuthenticationTest extends AbstractRestApiScenarioTest {

    private static final String ISSUER = "https://passes.example.test";
    private static final String API_AUDIENCE = ISSUER + "/api";
    private static final String OWN_SCOPE = "marketplace.own";
    private static final String INVALID_TOKEN = "Bearer realm=\"api\", error=\"invalid_token\"";
    private static final String INSUFFICIENT_SCOPE = "Bearer realm=\"api\", error=\"insufficient_scope\"";
    private static final String ADVERTISEMENT = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER"}""";

    private static final RSAKey SIGNING_KEY = newKey("test-key");
    private static final AtomicInteger KEY_REQUESTS = new AtomicInteger();
    private static final AtomicBoolean KEY_ADDRESS_DOWN = new AtomicBoolean();
    private static final HttpServer KEY_SERVER = startKeyServer();

    @Autowired private ActorIdentityService actorIdentityService;
    @Autowired private JdbcClient database;

    @DynamicPropertySource
    static void passSettings(DynamicPropertyRegistry registry) {
        registry.add("marketplace.auth.issuer", () -> ISSUER);
        registry.add("marketplace.auth.internal-base-url", () -> "http://localhost:" + KEY_SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stopKeyServer() {
        KEY_SERVER.stop(0);
    }

    @Test
    @Order(1)
    void applicationStart_doesNotCallTheKeyAddress() {
        assertThat(KEY_REQUESTS).hasValue(0);
    }

    @Test
    void passWithTheOwnContentScope_readsAndWritesOwnContent() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Pass Writer");
        String pass = pass(user, claims -> { });

        perform(get("/api/users/me"), pass).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.id()));
        String created = perform(advertisementCreate(), pass)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String path = "/api/advertisements/" + JsonScenarioUtils.extractId(created);
        String etag = perform(get(path), pass).andExpect(status().isOk()).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        perform(delete(path).header(HttpHeaders.IF_MATCH, etag), pass).andExpect(status().isNoContent());
    }

    @Test
    void passForTheMcpAudience_isAccepted() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Mcp Audience");

        perform(get("/api/users/me"), pass(user, claims -> claims.audience(ISSUER + "/mcp"))).andExpect(status().isOk());
    }

    @Test
    void passWithoutTheOwnContentScope_reads_butEveryWriteIsForbidden() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Read Only");
        String pass = pass(user, claims -> claims.claim("scope", "openid"));

        perform(get("/api/users/me"), pass).andExpect(status().isOk());
        perform(advertisementCreate(), pass)
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, INSUFFICIENT_SCOPE));
        perform(delete("/api/advertisements/1"), pass(user, claims -> claims.claim("scope", null)))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, INSUFFICIENT_SCOPE));
    }

    @Test
    void passOnApiKeyManagement_isForbidden_andTheKeyItselfStillWorks() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Key Guard");
        String pass = pass(user, claims -> { });

        perform(get("/api/api-keys"), pass)
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, INSUFFICIENT_SCOPE));
        perform(delete("/api/api-keys/1"), pass).andExpect(status().isForbidden());
        perform(get("/api/api-keys"), user.rawApiKey()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        perform(advertisementCreate(), user.rawApiKey()).andExpect(status().isCreated());
    }

    @Test
    void passWithAWrongClaim_isRefused() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Wrong Claims");
        Instant now = Instant.now();
        List<Consumer<JWTClaimsSet.Builder>> faults = List.of(
                claims -> claims.audience("https://other.example.test/api"),
                claims -> claims.audience("marketplace-site"),
                claims -> claims.claim("aud", null),
                claims -> claims.issuer("https://other.example.test"),
                claims -> claims.claim("iss", null),
                claims -> claims.issueTime(Date.from(now.minus(2, ChronoUnit.HOURS)))
                        .expirationTime(Date.from(now.minus(1, ChronoUnit.HOURS))),
                claims -> claims.expirationTime(null),
                claims -> claims.notBeforeTime(Date.from(now.plus(1, ChronoUnit.HOURS))),
                claims -> claims.subject(null),
                claims -> claims.subject(" "),
                claims -> claims.subject(UUID.randomUUID().toString()),
                claims -> claims.claim("cnf", Map.of("jkt", "thumbprint")));

        for (Consumer<JWTClaimsSet.Builder> fault : faults) {
            assertRefused(pass(user, fault));
        }
    }

    @Test
    void passNotSignedByTheIssuersKeyWithRs256_isRefused() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Wrong Signature");
        JWTClaimsSet claims = claims(user).build();

        assertRefused(signed(newKey(SIGNING_KEY.getKeyID()), JWSAlgorithm.RS256, claims));
        assertRefused(signed(newKey("unpublished-key"), JWSAlgorithm.RS256, claims));
        assertRefused(signed(SIGNING_KEY, JWSAlgorithm.RS512, claims));
        assertRefused(new PlainJWT(claims).serialize());
        SignedJWT keyedWithThePublicKey = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(SIGNING_KEY.getKeyID()).build(), claims);
        keyedWithThePublicKey.sign(new MACSigner(SIGNING_KEY.toRSAPublicKey().getEncoded()));
        assertRefused(keyedWithThePublicKey.serialize());
        assertRefused("not.a.pass");
    }

    @Test
    void passOfADeletedAccount_isRefused() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Deleted Account");
        String pass = pass(user, claims -> { });
        database.sql("UPDATE user_information SET deleted_at = now() WHERE id = :id").param("id", user.id()).update();

        assertRefused(pass);
    }

    @Test
    void badBearerValueOnAPublicRead_isRefused_whileNoValueReads() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Public Reader");

        mockMvc.perform(get("/api/advertisements")).andExpect(status().isOk());
        perform(get("/api/advertisements"), "not-a-real-key")
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, INVALID_TOKEN));
        perform(get("/api/advertisements"), pass(user, claims -> claims.audience("elsewhere")))
                .andExpect(status().isUnauthorized());
        perform(get("/api/advertisements"), pass(user, claims -> { })).andExpect(status().isOk());
    }

    @Test
    void unreachableKeyAddress_answersServiceUnavailable() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Key Outage");
        // A key id nobody has seen forces a fresh fetch, whatever is cached.
        String pass = signed(newKey("outage-" + UUID.randomUUID()), JWSAlgorithm.RS256, claims(user).build());
        KEY_ADDRESS_DOWN.set(true);
        try {
            perform(get("/api/users/me"), pass)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message", containsString("temporarily unavailable")));
            perform(get("/api/users/me"), user.rawApiKey()).andExpect(status().isOk());
        } finally {
            KEY_ADDRESS_DOWN.set(false);
        }
    }

    @Test
    void writeLimit_countsPassWritesTogetherWithKeyWritesOfTheSameAccount() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Limited Writer");
        String pass = pass(user, claims -> { });

        for (int write = 1; write <= 3; write++) {
            perform(advertisementCreate(), pass).andExpect(status().isCreated());
        }
        for (int write = 4; write <= 5; write++) {
            perform(advertisementCreate(), user.rawApiKey()).andExpect(status().isCreated());
        }

        perform(advertisementCreate(), pass).andExpect(status().isTooManyRequests());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String bearerValue) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerValue));
    }

    private void assertRefused(String pass) throws Exception {
        perform(get("/api/users/me"), pass)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, INVALID_TOKEN));
    }

    private static MockHttpServletRequestBuilder advertisementCreate() {
        return post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(ADVERTISEMENT);
    }

    /** The claims of a valid pass of the user, whose subject is linked to the account. */
    private JWTClaimsSet.Builder claims(RegisteredUser user) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(actorIdentityService.subjectFor(ISSUER, user.id()))
                .audience(API_AUDIENCE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(5, ChronoUnit.MINUTES)))
                .claim("scope", OWN_SCOPE);
    }

    private String pass(RegisteredUser user, Consumer<JWTClaimsSet.Builder> change) throws JOSEException {
        JWTClaimsSet.Builder claims = claims(user);
        change.accept(claims);
        return signed(SIGNING_KEY, JWSAlgorithm.RS256, claims.build());
    }

    private static String signed(RSAKey key, JWSAlgorithm algorithm, JWTClaimsSet claims) throws JOSEException {
        SignedJWT pass = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(key.getKeyID()).build(), claims);
        pass.sign(new RSASSASigner(key));
        return pass.serialize();
    }

    private static RSAKey newKey(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("No test key", e);
        }
    }

    private static HttpServer startKeyServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] keys = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/oauth2/jwks", exchange -> {
                KEY_REQUESTS.incrementAndGet();
                if (KEY_ADDRESS_DOWN.get()) {
                    exchange.sendResponseHeaders(503, -1);
                } else {
                    exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                    exchange.sendResponseHeaders(200, keys.length);
                    exchange.getResponseBody().write(keys);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("No stub key address", e);
        }
    }
}
