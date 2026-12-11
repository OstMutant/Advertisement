package org.ost.integrationtests.level2.restapi;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.orchestrator.services.CreationChannelService;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.model.EntityRef;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.ost.integrationtests.support.PassIssuerStub.ISSUER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The creation channel of advertisements and provider profiles: API for a pass or key request, SITE for a direct save, kept by edits and restores and never exposed by the REST API. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(classes = RestApiTestStack.class, properties = {
        "marketplace.registration.max-per-hour=100000",
        "spring.datasource.hikari.maximum-pool-size=10"
})
@RestApiTestAutoConfig
class RestCreationChannelTest extends AbstractRestApiScenarioTest {

    private static final String ADVERTISEMENTS = "/api/advertisements";
    private static final String PROFILES = "/api/provider-profiles";
    private static final String ADVERTISEMENT = """
            {"title":"Plumbing","description":"Fast","adKind":"OFFER"}""";
    private static final String EDITED_ADVERTISEMENT = """
            {"title":"Edited","description":"Fast","adKind":"OFFER"}""";
    private static final String PROFILE = """
            {"kind":"MASTER","about":"Experienced plumber"}""";

    private static final PassIssuerStub PASSES = new PassIssuerStub();

    @Autowired private ActorIdentityService actorIdentityService;
    @Autowired private AdvertisementSaveService advertisementSaveService;
    @Autowired private CreationChannelService creationChannelService;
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
    void advertisementCreatedWithPass_recordsApi() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Pass Creator");
        long id = createThrough(ADVERTISEMENTS, ADVERTISEMENT, pass(owner));

        assertThat(createdViaOfAdvertisement(id)).isEqualTo("API");
    }

    @Test
    void advertisementCreatedWithApiKey_recordsApi() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Key Creator");
        long id = createThrough(ADVERTISEMENTS, ADVERTISEMENT, owner.rawApiKey());

        assertThat(createdViaOfAdvertisement(id)).isEqualTo("API");
    }

    @Test
    void providerProfileCreatedWithPass_recordsApi() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Pass Provider");
        long id = createThrough(PROFILES, PROFILE, pass(owner));

        assertThat(createdViaOfProfile(id)).isEqualTo("API");
    }

    @Test
    void providerProfileCreatedWithApiKey_recordsApi() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Key Provider");
        long id = createThrough(PROFILES, PROFILE, owner.rawApiKey());

        assertThat(createdViaOfProfile(id)).isEqualTo("API");
    }

    @Test
    void advertisementSavedDirectly_recordsSite() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Site Author");
        long id = saveFromSite(owner, "Site");

        assertThat(createdViaOfAdvertisement(id)).isEqualTo("SITE");
    }

    @Test
    void editThroughRest_keepsSite() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Site Editor");
        long id = saveFromSite(owner, "Site");
        String adUrl = ADVERTISEMENTS + "/" + id;

        mockMvc.perform(put(adUrl).header(HttpHeaders.IF_MATCH, etagOf(owner, adUrl))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.rawApiKey())
                        .contentType(MediaType.APPLICATION_JSON).content(EDITED_ADVERTISEMENT))
                .andExpect(status().isOk());

        assertThat(createdViaOfAdvertisement(id)).isEqualTo("SITE");
    }

    @Test
    void restoreFromHistory_keepsSite() throws Exception {
        registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Restorer");
        long id = saveFromSite(owner, "Original");
        String adUrl = ADVERTISEMENTS + "/" + id;
        mockMvc.perform(put(adUrl).header(HttpHeaders.IF_MATCH, etagOf(owner, adUrl))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.rawApiKey())
                        .contentType(MediaType.APPLICATION_JSON).content(EDITED_ADVERTISEMENT))
                .andExpect(status().isOk());
        long creationSnapshotId = snapshotIdOf(historyEntries(owner, adUrl + "/history").getLast());

        mockMvc.perform(post(adUrl + "/history/" + creationSnapshotId + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.rawApiKey())
                        .header(HttpHeaders.IF_MATCH, etagOf(owner, adUrl)))
                .andExpect(status().isOk());

        assertThat(createdViaOfAdvertisement(id)).isEqualTo("SITE");
    }

    @Test
    void nullCreationChannel_readsEmpty() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Legacy Owner");
        long advertisementId = saveFromSite(owner, "Legacy");
        long profileId = createThrough(PROFILES, PROFILE, owner.rawApiKey());
        database.sql("UPDATE advertisement SET created_via = NULL WHERE id = :id").param("id", advertisementId).update();
        database.sql("UPDATE provider_profile SET created_via = NULL WHERE id = :id").param("id", profileId).update();

        assertThat(creationChannelService.findForAdvertisement(admin.id(), advertisementId)).isEmpty();
        assertThat(creationChannelService.findForProviderProfile(admin.id(), profileId)).isEmpty();
    }

    @Test
    void publicReads_neverContainCreationChannel() throws Exception {
        RegisteredUser owner = registerUserAndIssueApiKey("Public Reader");
        long advertisementId = createThrough(ADVERTISEMENTS, ADVERTISEMENT, owner.rawApiKey());
        long profileId = createThrough(PROFILES, PROFILE, owner.rawApiKey());

        List<String> bodies = List.of(
                publicGet(ADVERTISEMENTS),
                publicGet(ADVERTISEMENTS + "/" + advertisementId),
                publicGet(PROFILES),
                publicGet(PROFILES + "/" + profileId));

        for (String body : bodies) {
            assertThat(body).doesNotContain("createdVia").doesNotContain("created_via");
        }
    }

    private String publicGet(String url) throws Exception {
        return mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Saves an advertisement through the orchestrator service with the owner signed in as on the site. */
    private long saveFromSite(RegisteredUser owner, String title) {
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, title, "Desc", AdKind.OFFER, Set.of(), null, null);
        SecurityContextHolder.getContext().setAuthentication(new PreAuthenticatedAuthenticationToken(owner.id(), null, List.of()));
        try {
            return advertisementSaveService.save(dto, owner.id(), (EntityRef ref) -> null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long createThrough(String url, String body, String bearerValue) throws Exception {
        String response = mockMvc.perform(post(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerValue)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonScenarioUtils.extractId(response);
    }

    private String createdViaOfAdvertisement(long id) {
        return database.sql("SELECT created_via FROM advertisement WHERE id = :id").param("id", id).query(String.class).single();
    }

    private String createdViaOfProfile(long id) {
        return database.sql("SELECT created_via FROM provider_profile WHERE id = :id").param("id", id).query(String.class).single();
    }

    private String etagOf(RegisteredUser viewer, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.rawApiKey()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
    }

    private List<Map<String, Object>> historyEntries(RegisteredUser viewer, String historyUrl) throws Exception {
        String json = mockMvc.perform(get(historyUrl).header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.rawApiKey()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$");
    }

    private static long snapshotIdOf(Map<String, Object> historyEntry) {
        return ((Number) historyEntry.get("snapshotId")).longValue();
    }

    private String pass(RegisteredUser user) throws JOSEException {
        return PASSES.sign(PASSES.claims(actorIdentityService.subjectFor(ISSUER, user.id())).build());
    }
}
