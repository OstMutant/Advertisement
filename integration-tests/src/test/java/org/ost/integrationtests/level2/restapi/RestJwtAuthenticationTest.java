package org.ost.integrationtests.level2.restapi;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.services.ActorIdentityService;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.ost.integrationtests.support.PassIssuerStub.ISSUER;
import static org.ost.integrationtests.support.PassIssuerStub.newKey;
import static org.ost.integrationtests.support.PassIssuerStub.signed;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The real REST security chain with an issuer configured: signed passes, checked against a stub key address on loopback, work next to API keys. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@SpringBootTest(classes = RestApiTestStack.class, properties = {
        "marketplace.registration.max-per-hour=100000",
        "marketplace.rest-api.write-limit.max-requests=5",
        "spring.datasource.hikari.maximum-pool-size=2"
})
@RestApiTestAutoConfig
class RestJwtAuthenticationTest extends AbstractRestApiScenarioTest {

    private static final String INVALID_TOKEN = "Bearer realm=\"api\", error=\"invalid_token\"";
    private static final String INSUFFICIENT_SCOPE = "Bearer realm=\"api\", error=\"insufficient_scope\"";
    private static final String ADVERTISEMENT = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER"}""";

    private static final PassIssuerStub PASSES = new PassIssuerStub();

    @Autowired private ActorIdentityService actorIdentityService;
    @Autowired private JdbcClient database;

    @DynamicPropertySource
    static void passSettings(DynamicPropertyRegistry registry) {
        PASSES.registerSettings(registry);
    }

    @AfterAll
    static void stopKeyServer() {
        PASSES.stop();
    }

    @Test
    @Order(1)
    void applicationStart_doesNotCallTheKeyAddress() {
        assertThat(PASSES.keyRequests()).isZero();
    }

    // Answers 503 for a pass while the key address is down, the API key still working; runs before any key is cached.
    @Test
    @Order(2)
    void unreachableKeyAddress_answersServiceUnavailable() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Key Outage");
        String pass = pass(user, claims -> { });
        PASSES.keyAddressDown(true);
        try {
            perform(get("/api/users/me"), pass)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message", containsString("temporarily unavailable")));
            perform(get("/api/users/me"), user.rawApiKey()).andExpect(status().isOk());
        } finally {
            PASSES.keyAddressDown(false);
        }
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
    void passForTheApiAudience_isAccepted() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Api Audience");

        perform(get("/api/users/me"), pass(user, claims -> claims.audience(ISSUER + "/api"))).andExpect(status().isOk());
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
                claims -> claims.audience(ISSUER),
                claims -> claims.audience(ISSUER + "/admin"),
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
        RSAKey signingKey = PASSES.signingKey();

        assertRefused(signed(newKey(signingKey.getKeyID()), JWSAlgorithm.RS256, claims));
        assertRefused(signed(newKey("unpublished-key"), JWSAlgorithm.RS256, claims));
        assertRefused(signed(signingKey, JWSAlgorithm.RS512, claims));
        assertRefused(new PlainJWT(claims).serialize());
        SignedJWT keyedWithThePublicKey = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(signingKey.getKeyID()).build(), claims);
        keyedWithThePublicKey.sign(new MACSigner(signingKey.toRSAPublicKey().getEncoded()));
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
        return PASSES.claims(actorIdentityService.subjectFor(ISSUER, user.id()));
    }

    private String pass(RegisteredUser user, Consumer<JWTClaimsSet.Builder> change) throws JOSEException {
        JWTClaimsSet.Builder claims = claims(user);
        change.accept(claims);
        return PASSES.sign(claims.build());
    }
}
