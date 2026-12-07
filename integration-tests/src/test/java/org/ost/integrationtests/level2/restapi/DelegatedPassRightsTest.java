package org.ost.integrationtests.level2.restapi;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.platform.user.model.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.ost.integrationtests.support.PassIssuerStub.ISSUER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Over the real REST chain, a signed pass with the own-content scope carries none of its account's role rights and never deletes an account, while the account's API key keeps them. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(classes = RestApiTestStack.class, properties = {
        "marketplace.registration.max-per-hour=100000",
        "spring.datasource.hikari.maximum-pool-size=2"
})
@RestApiTestAutoConfig
class DelegatedPassRightsTest extends AbstractRestApiScenarioTest {

    private static final String TIMELINE = "/api/audit/timeline";
    private static final String QUEUE = "/api/moderation/queue";
    private static final String USERS = "/api/users";
    private static final String ADVERTISEMENTS = "/api/advertisements";
    private static final String PROFILES = "/api/provider-profiles";
    private static final String ADVERTISEMENT = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER"}""";
    private static final String EDITED_ADVERTISEMENT = """
            {"title":"Edited","description":"Fast","adKind":"OFFER"}""";
    private static final String PROFILE = """
            {"kind":"MASTER","about":"Experienced plumber","phone":"+380501234567"}""";
    private static final String EDITED_PROFILE = """
            {"kind":"MASTER","about":"Edited"}""";
    private static final String SUPPORT_PROFILE = """
            {"kind":"SUPPORT","about":"Support desk"}""";
    private static final String CATEGORY = """
            {"type":"CATEGORY","translations":[{"locale":"en","name":"Pipes","description":"Pipes"},{"locale":"uk","name":"Труби","description":"Труби"}]}""";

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

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void userListAndAnotherUser_areRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser other = registerUserAndIssueApiKey("Other");
        String pass = pass(privileged);

        assertForbidden(get(USERS), pass);
        assertForbidden(get(userUrl(other)), pass);
        perform(get(userUrl(privileged)), pass).andExpect(status().isOk());

        perform(get(USERS), privileged.rawApiKey()).andExpect(status().isOk());
        perform(get(userUrl(other)), privileged.rawApiKey()).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void moderationQueueAndDecisions_areRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        RegisteredUser reviewer = registerUserAndIssueApiKey("Reviewer");
        RegisteredUser stranger = registerUserAndIssueApiKey("Stranger");
        long profileId = create(PROFILES, PROFILE, owner);
        long feedbackId = create(PROFILES + "/" + profileId + "/feedback", """
                {"rating":5,"text":"Great"}""", reviewer);
        perform(json(post("/api/feedback/" + feedbackId + "/flags"), """
                {"reason":"Spam"}"""), stranger.rawApiKey()).andExpect(status().isNoContent());
        String decisions = "/api/moderation/feedback/" + feedbackId;
        String pass = pass(privileged);

        assertForbidden(get(QUEUE), pass);
        assertForbidden(post(decisions + "/approve"), pass);
        assertForbidden(post(decisions + "/confirm-violation"), pass);

        perform(get(QUEUE), privileged.rawApiKey()).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("HIDDEN"));
        perform(post(decisions + "/approve"), privileged.rawApiKey()).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void taxonCreateAndDelete_areRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        String pass = pass(privileged);

        assertForbidden(json(post("/api/taxons"), CATEGORY), pass);
        String taxonUrl = "/api/taxons/" + create("/api/taxons", CATEGORY, privileged);
        String etag = etag(taxonUrl, privileged);
        assertForbidden(delete(taxonUrl).header(HttpHeaders.IF_MATCH, etag), pass);

        perform(delete(taxonUrl).header(HttpHeaders.IF_MATCH, etag), privileged.rawApiKey()).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void auditTimelineAndForeignContactViews_areRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        String views = PROFILES + "/" + create(PROFILES, PROFILE, owner) + "/contact/views";
        String pass = pass(privileged);

        assertForbidden(get(TIMELINE), pass);
        assertForbidden(get(views), pass);
        perform(get(views), pass(owner)).andExpect(status().isOk());

        perform(get(TIMELINE), privileged.rawApiKey()).andExpect(status().isOk());
        perform(get(views), privileged.rawApiKey()).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void anotherUsersRoleChangeAndDeletion_areRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser other = registerUserAndIssueApiKey("Other");
        String etag = etag(userUrl(other), other);
        String promotion = """
                {"name":"Other","role":"MODERATOR"}""";
        String pass = pass(privileged);

        assertForbidden(json(put(userUrl(other)), promotion).header(HttpHeaders.IF_MATCH, etag), pass);
        assertForbidden(delete(userUrl(other)), pass);
        perform(get(userUrl(other)), other.rawApiKey()).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));

        // Only an administrator changes roles or deletes another account; a moderator's key is refused too.
        perform(json(put(userUrl(other)), promotion).header(HttpHeaders.IF_MATCH, etag), privileged.rawApiKey())
                .andExpect(status().is(role == Role.ADMIN ? 200 : 403));
        perform(delete(userUrl(other)), privileged.rawApiKey()).andExpect(status().is(role == Role.ADMIN ? 204 : 403));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void anotherUsersAdvertisement_isNotWritableThroughThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        String url = ADVERTISEMENTS + "/" + create(ADVERTISEMENTS, ADVERTISEMENT, owner);
        String etag = etag(url, owner);
        String pass = pass(privileged);

        assertForbidden(json(put(url), EDITED_ADVERTISEMENT).header(HttpHeaders.IF_MATCH, etag), pass);
        assertForbidden(delete(url).header(HttpHeaders.IF_MATCH, etag), pass);

        perform(json(put(url), EDITED_ADVERTISEMENT).header(HttpHeaders.IF_MATCH, etag), privileged.rawApiKey()).andExpect(status().isOk());
        perform(delete(url).header(HttpHeaders.IF_MATCH, etag(url, owner)), privileged.rawApiKey()).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void anotherUsersAdvertisementHistory_showsThePassOnlyItsOwnEntries(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        String url = ADVERTISEMENTS + "/" + create(ADVERTISEMENTS, ADVERTISEMENT, owner);
        String history = url + "/history";
        String pass = pass(privileged);
        perform(get(history), pass).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        perform(json(put(url), EDITED_ADVERTISEMENT).header(HttpHeaders.IF_MATCH, etag(url, owner)), privileged.rawApiKey())
                .andExpect(status().isOk());
        String seenByKey = perform(get(history), privileged.rawApiKey())
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        String ownersSnapshot = history + "/" + ((Number) JsonPath.read(seenByKey, "$[1].snapshotId")).longValue();

        perform(get(history), pass).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].actorId").value(privileged.id()));
        String etag = etag(url, owner);
        assertForbidden(get(ownersSnapshot), pass);
        assertForbidden(post(ownersSnapshot + "/restore").header(HttpHeaders.IF_MATCH, etag), pass);

        perform(get(ownersSnapshot), privileged.rawApiKey()).andExpect(status().isOk());
        perform(post(ownersSnapshot + "/restore").header(HttpHeaders.IF_MATCH, etag), privileged.rawApiKey()).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void anotherUsersProviderProfile_isNotWritableThroughThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        String url = PROFILES + "/" + create(PROFILES, PROFILE, owner);
        String etag = etag(url, owner);
        String pass = pass(privileged);

        assertForbidden(json(put(url), EDITED_PROFILE).header(HttpHeaders.IF_MATCH, etag), pass);
        assertForbidden(delete(url).header(HttpHeaders.IF_MATCH, etag), pass);

        // Only the owner or an administrator writes a profile; a moderator's key is refused too.
        perform(json(put(url), EDITED_PROFILE).header(HttpHeaders.IF_MATCH, etag), privileged.rawApiKey())
                .andExpect(status().is(role == Role.ADMIN ? 200 : 403));
        perform(delete(url).header(HttpHeaders.IF_MATCH, etag(url, owner)), privileged.rawApiKey())
                .andExpect(status().is(role == Role.ADMIN ? 204 : 403));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "MODERATOR"})
    void supportProviderType_isRefusedToThePass(Role role) throws Exception {
        RegisteredUser privileged = registerAndIssueApiKey("Account", role);
        String pass = pass(privileged);

        assertForbidden(json(post(PROFILES), SUPPORT_PROFILE), pass);
        String url = PROFILES + "/" + createWith(PROFILES, PROFILE, pass);
        assertForbidden(patch(url).header(HttpHeaders.IF_MATCH, etag(url, privileged))
                .contentType("application/merge-patch+json").content("""
                        {"kind":"SUPPORT"}"""), pass);

        perform(json(put(url), SUPPORT_PROFILE).header(HttpHeaders.IF_MATCH, etag(url, privileged)), privileged.rawApiKey())
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("SUPPORT"));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void ownContentAndName_areWritableThroughThePass(Role role) throws Exception {
        RegisteredUser user = registerAndIssueApiKey("Account", role);
        String pass = pass(user);

        String advertisement = ADVERTISEMENTS + "/" + createWith(ADVERTISEMENTS, ADVERTISEMENT, pass);
        perform(json(put(advertisement), EDITED_ADVERTISEMENT).header(HttpHeaders.IF_MATCH, etag(advertisement, user)), pass)
                .andExpect(status().isOk());
        perform(delete(advertisement).header(HttpHeaders.IF_MATCH, etag(advertisement, user)), pass).andExpect(status().isNoContent());

        String profile = PROFILES + "/" + createWith(PROFILES, PROFILE, pass);
        perform(json(put(profile), EDITED_PROFILE).header(HttpHeaders.IF_MATCH, etag(profile, user)), pass)
                .andExpect(status().isOk()).andExpect(jsonPath("$.about").value("Edited"));

        perform(json(put(userUrl(user)), """
                {"name":"Renamed","role":"%s"}""".formatted(role)).header(HttpHeaders.IF_MATCH, etag(userUrl(user), user)), pass)
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Renamed"));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void ownAccountDeletion_isRefusedToThePass(Role role) throws Exception {
        RegisteredUser user = registerAndIssueApiKey("Account", role);

        assertForbidden(delete(userUrl(user)), pass(user));
        perform(get("/api/users/me"), user.rawApiKey()).andExpect(status().isOk());

        // With a key an administrator still may not delete their own account; everyone else may.
        perform(delete(userUrl(user)), user.rawApiKey()).andExpect(status().is(role == Role.ADMIN ? 403 : 204));
    }

    private String pass(RegisteredUser user) throws JOSEException {
        return PASSES.sign(PASSES.claims(actorIdentityService.subjectFor(ISSUER, user.id())).build());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String bearerValue) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerValue));
    }

    // A refusal for a missing scope carries a challenge header; a refusal for missing rights does not.
    private void assertForbidden(MockHttpServletRequestBuilder request, String pass) throws Exception {
        perform(request, pass)
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
    }

    private long create(String url, String body, RegisteredUser user) throws Exception {
        return createWith(url, body, user.rawApiKey());
    }

    private long createWith(String url, String body, String bearerValue) throws Exception {
        return JsonScenarioUtils.extractId(perform(json(post(url), body), bearerValue)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private String etag(String url, RegisteredUser viewer) throws Exception {
        return perform(get(url), viewer.rawApiKey()).andExpect(status().isOk()).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String userUrl(RegisteredUser user) {
        return USERS + "/" + user.id();
    }
}
