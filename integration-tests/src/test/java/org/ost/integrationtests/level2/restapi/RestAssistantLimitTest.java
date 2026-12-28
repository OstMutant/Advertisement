package org.ost.integrationtests.level2.restapi;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.user.model.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ost.integrationtests.support.PassIssuerStub.ISSUER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The daily limits of a delegated pass over the real REST chain and the counters in the database: three advertisements created and two deleted per account, two provider profiles created and five deleted; the race of two creations calls the save service. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(classes = RestApiTestStack.class, properties = {
        "marketplace.registration.max-per-hour=100000",
        "marketplace.assistant-limits.created-per-day=3",
        "marketplace.assistant-limits.deleted-per-day=2",
        "marketplace.assistant-limits.profiles-created-per-day=2",
        "marketplace.assistant-limits.profiles-deleted-per-day=5",
        "spring.datasource.hikari.maximum-pool-size=10"
})
@RestApiTestAutoConfig
class RestAssistantLimitTest extends AbstractRestApiScenarioTest {

    private static final String ADVERTISEMENT = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER"}""";
    private static final String PROFILE = """
            {"kind":"MASTER","about":"Plumber"}""";
    private static final String UNKNOWN_CATEGORY = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER","categoryIds":[999999]}""";

    private static final PassIssuerStub PASSES = new PassIssuerStub();

    @Autowired private ActorIdentityService actorIdentityService;
    @Autowired private JdbcClient database;
    @Autowired private AdvertisementRestoreService restoreService;
    @Autowired private AuditQueryService auditQueryService;
    @Autowired private AdvertisementSaveService advertisementSaveService;
    @Autowired private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void passSettings(DynamicPropertyRegistry registry) {
        PASSES.registerSettings(registry);
    }

    @AfterAll
    static void stopKeyServer() {
        PASSES.stop();
    }

    @Test
    void creationOverTheLimit_isRefusedWithRetryAfter_andWritesNothing() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Creator");
        String pass = pass(user, "assistant-one");
        createThree(pass);

        perform(advertisement(ADVERTISEMENT), pass)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        assertThat(advertisementsOf(user)).isEqualTo(3);
    }

    @Test
    void twoClientsOfOneAccount_shareTheBudget_andAnotherAccountHasItsOwn() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Two Clients");
        createThree(pass(user, "assistant-one"));

        perform(advertisement(ADVERTISEMENT), pass(user, "assistant-two")).andExpect(status().isTooManyRequests());

        RegisteredUser other = registerUserAndIssueApiKey("Own Budget");
        perform(advertisement(ADVERTISEMENT), pass(other, "assistant-one")).andExpect(status().isCreated());
    }

    @Test
    void anApiKey_isNotLimited() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Script");
        createThree(pass(user, "assistant-one"));

        perform(advertisement(ADVERTISEMENT), user.rawApiKey()).andExpect(status().isCreated());
    }

    @Test
    void aFailedCreationAndAnEdit_costNothing() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Careful");
        String pass = pass(user, "assistant-one");
        perform(advertisement(UNKNOWN_CATEGORY), pass).andExpect(status().is4xxClientError());

        String path = create(pass);
        perform(put(path).header(HttpHeaders.IF_MATCH, etagOf(path, pass))
                .contentType(MediaType.APPLICATION_JSON).content(ADVERTISEMENT), pass).andExpect(status().isOk());
        create(pass);
        create(pass);

        perform(advertisement(ADVERTISEMENT), pass).andExpect(status().isTooManyRequests());
    }

    @Test
    void deletionOverTheLimit_isRefused_andTheAdvertisementStays() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Remover");
        String pass = pass(user, "assistant-one");
        String first = create(pass);
        String second = create(pass);
        String third = create(pass);
        remove(first, pass).andExpect(status().isNoContent());
        remove(second, pass).andExpect(status().isNoContent());

        remove(third, pass)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        perform(get(third), pass).andExpect(status().isOk());
        remove(third, user.rawApiKey()).andExpect(status().isNoContent());
    }

    @Test
    void aStaleDeletion_costsNothing() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Stale");
        String pass = pass(user, "assistant-one");
        String first = create(pass);
        String second = create(pass);
        perform(delete(first).header(HttpHeaders.IF_MATCH, "\"999\""), pass).andExpect(status().isPreconditionFailed());

        remove(first, pass).andExpect(status().isNoContent());
        remove(second, pass).andExpect(status().isNoContent());
    }

    @Test
    void restoreByAModerator_doesNotGiveTheDeletionBack_andKeepsTheCreationMark() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Restored");
        RegisteredUser moderator = registerAndIssueApiKey("Moderator", Role.MODERATOR);
        String pass = pass(user, "assistant-one");
        String first = create(pass);
        String second = create(pass);
        long firstId = Long.parseLong(first.substring(first.lastIndexOf('/') + 1));
        String createdVia = createdVia(firstId);
        assertThat(createdVia).isEqualTo("API");
        remove(first, pass).andExpect(status().isNoContent());
        long snapshotId = auditQueryService.getEntityActivity(moderator.id(), EntityType.ADVERTISEMENT, firstId).stream()
                .filter(item -> item.actionType() == ActionType.DELETED)
                .findFirst().orElseThrow().snapshotId();

        runAs(moderator.id(), List.of(), () -> restoreService.restore(firstId, snapshotId, moderator.id()));

        perform(get(first), pass).andExpect(status().isOk());
        assertThat(createdVia(firstId)).isEqualTo(createdVia);
        remove(first, pass).andExpect(status().isNoContent());
        remove(second, pass)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void parallelCreations_neverPassTheLimit() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Parallel");
        String pass = pass(user, "assistant-one");
        create(pass);
        create(pass);
        // Over HTTP the second request would wait on the write counter of the request filter, not on the assistant limit.
        Runnable createInService = () -> runAs(user.id(), List.of(new SimpleGrantedAuthority(CredentialScopeHook.DELEGATED_PASS_AUTHORITY)),
                () -> advertisementSaveService.save(new AdvertisementSaveDto(null, "Plumbing", "Fast", AdKind.OFFER, Set.of(), null, null),
                        user.id(), ref -> null));

        OverlappingTransactions.Outcome outcome = OverlappingTransactions.run(transactionManager, database, createInService, createInService);

        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(TooManyAttemptsException.class);
        assertThat(advertisementsOf(user)).isEqualTo(3);
    }

    @Test
    void profileCreationOverTheLimit_isRefusedWithRetryAfter_andNoProfileIsCreated() throws Exception {
        RegisteredUser user = registerUserAndIssueApiKey("Profiler");
        String pass = pass(user, "assistant-one");
        String first = createProfile(pass);
        remove(first, pass).andExpect(status().isNoContent());
        String second = createProfile(pass);
        remove(second, pass).andExpect(status().isNoContent());

        perform(post("/api/provider-profiles").contentType(MediaType.APPLICATION_JSON).content(PROFILE), pass)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        assertThat(profilesOf(user)).isZero();
    }

    private String createProfile(String bearerValue) throws Exception {
        String created = perform(post("/api/provider-profiles").contentType(MediaType.APPLICATION_JSON).content(PROFILE), bearerValue)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "/api/provider-profiles/" + JsonScenarioUtils.extractId(created);
    }

    private long profilesOf(RegisteredUser user) {
        return database.sql("SELECT COUNT(*) FROM provider_profile WHERE actor_id = :id")
                .param("id", user.id()).query(Long.class).single();
    }

    private void createThree(String bearerValue) throws Exception {
        create(bearerValue);
        create(bearerValue);
        create(bearerValue);
    }

    private String create(String bearerValue) throws Exception {
        String created = perform(advertisement(ADVERTISEMENT), bearerValue)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "/api/advertisements/" + JsonScenarioUtils.extractId(created);
    }

    private ResultActions remove(String path, String bearerValue) throws Exception {
        return perform(delete(path).header(HttpHeaders.IF_MATCH, etagOf(path, bearerValue)), bearerValue);
    }

    private String etagOf(String path, String bearerValue) throws Exception {
        return perform(get(path), bearerValue).andExpect(status().isOk()).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String bearerValue) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerValue));
    }

    private static MockHttpServletRequestBuilder advertisement(String body) {
        return post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private long advertisementsOf(RegisteredUser user) {
        return database.sql("SELECT COUNT(*) FROM advertisement WHERE created_by = :id")
                .param("id", user.id()).query(Long.class).single();
    }

    private String createdVia(long adId) {
        return database.sql("SELECT created_via FROM advertisement WHERE id = :id").param("id", adId).query(String.class).single();
    }

    private String pass(RegisteredUser user, String clientId) throws JOSEException {
        JWTClaimsSet.Builder claims = PASSES.claims(actorIdentityService.subjectFor(ISSUER, user.id())).claim("client_id", clientId);
        return PASSES.sign(claims.build());
    }
}
