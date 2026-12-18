package org.ost.integrationtests.level2.restapi;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.exception.AdvertisementOwnerDeletedException;
import org.ost.orchestrator.services.AdvertisementRestoreService;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.orchestrator.services.UserDeleteService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.user.model.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.ost.integrationtests.support.TestImages.PNG_BYTES;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Restoring a deleted advertisement through the real REST stack: what comes back, and what a refused restore leaves untouched. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(classes = RestApiTestStack.class, properties = {
        "marketplace.registration.max-per-hour=100000",
        "spring.datasource.hikari.maximum-pool-size=10"
})
@RestApiTestAutoConfig
class RestAdvertisementRestoreTest extends AbstractRestApiScenarioTest {

    private static final String ADVERTISEMENTS = "/api/advertisements";
    private static final long UNKNOWN_SNAPSHOT_ID = 999_999_999L;

    @Autowired private AdvertisementSaveService advertisementSaveService;
    @Autowired private AdvertisementRestoreService restoreService;
    @Autowired private AuditQueryService auditQueryService;
    @Autowired private JdbcClient database;
    @Autowired private UserDeleteService userDeleteService;

    /** A deleted advertisement: its category and city, and the one photo that was still present at the deletion. */
    private record Deleted(long advertisementId, long categoryId, long cityId, String keptUrl) {
    }

    @BeforeEach
    void stubStorage() throws Exception {
        when(storageService.upload(any(), any(), any(), anyLong(), any()))
                .thenAnswer(invocation -> "http://storage.test/" + UUID.randomUUID());
    }

    @Test
    void administratorRestores_rowCategoriesCityPhotoAndHistory() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Restorable");
        long adId = deleted.advertisementId();

        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));

        assertRestored(admin, deleted);
    }

    @Test
    void administratorRestores_photosComeBackAfterGallerySnapshotsAreErased() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Erased gallery");
        long adId = deleted.advertisementId();
        long snapshotId = deletedSnapshotId(admin, adId);
        database.sql("DELETE FROM attachment_snapshot").update();

        restoreAs(admin.id(), List.of(), adId, snapshotId);

        assertRestored(admin, deleted);
    }

    @Test
    void regularUser_isRefusedAndNothingChanges() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Refused");
        long adId = deleted.advertisementId();

        assertThatThrownBy(() -> restoreAs(owner.id(), List.of(), adId, deletedSnapshotId(admin, adId)))
                .isInstanceOf(AccessDeniedException.class);

        assertStillDeleted(deleted);
    }

    @Test
    void moderatorWithDelegatedPass_isRefusedAndNothingChanges() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        RegisteredUser moderator = registerAndIssueApiKey("Moderator", Role.MODERATOR);
        Deleted deleted = deletedAdvertisement(admin, owner, "Delegated");
        long adId = deleted.advertisementId();
        List<GrantedAuthority> delegatedPass = List.of(new SimpleGrantedAuthority(CredentialScopeHook.DELEGATED_PASS_AUTHORITY));

        assertThatThrownBy(() -> restoreAs(moderator.id(), delegatedPass, adId, deletedSnapshotId(admin, adId)))
                .isInstanceOf(AccessDeniedException.class);

        assertStillDeleted(deleted);
    }

    @Test
    void ownerAccountDeleted_rollsBackEverything() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Orphaned");
        long adId = deleted.advertisementId();
        long snapshotId = deletedSnapshotId(admin, adId);
        database.sql("UPDATE user_information SET deleted_at = now() WHERE id = :id").param("id", owner.id()).update();

        assertThatThrownBy(() -> restoreAs(admin.id(), List.of(), adId, snapshotId))
                .isInstanceOf(AdvertisementOwnerDeletedException.class);

        assertStillDeleted(deleted);
    }

    @Test
    void secondRestore_isRefusedAndLeavesTheFirstRestoreInPlace() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Twice restored");
        long adId = deleted.advertisementId();
        long snapshotId = deletedSnapshotId(admin, adId);
        restoreAs(admin.id(), List.of(), adId, snapshotId);

        assertThatThrownBy(() -> restoreAs(admin.id(), List.of(), adId, snapshotId))
                .isInstanceOf(StaleWriteException.class);

        assertRestored(admin, deleted);
        assertThat(actionTypes(admin, adId)).containsOnlyOnce(ActionType.RESTORED);
    }

    @Test
    void unknownSnapshot_isRefusedAndNothingChanges() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Unknown snapshot");

        assertThatThrownBy(() -> restoreAs(admin.id(), List.of(), deleted.advertisementId(), UNKNOWN_SNAPSHOT_ID))
                .isInstanceOf(java.util.NoSuchElementException.class);

        assertStillDeleted(deleted);
    }

    @Test
    void snapshotOfAnOlderDeletion_isRefusedAndNothingChanges() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Deleted again");
        long adId = deleted.advertisementId();
        long olderDeletionSnapshot = deletedSnapshotId(admin, adId);
        restoreAs(admin.id(), List.of(), adId, olderDeletionSnapshot);
        editTitle(owner, deleted, "Changed after restore");
        deleteAdvertisement(owner, adId);
        assertThat(deletedSnapshotId(admin, adId)).isNotEqualTo(olderDeletionSnapshot);

        assertThatThrownBy(() -> restoreAs(admin.id(), List.of(), adId, olderDeletionSnapshot))
                .isInstanceOf(StaleWriteException.class);

        assertThat(isDeleted(adId)).isTrue();
        assertThat(activePhotoUrls(adId)).isEmpty();
    }

    @Test
    void deleteRestoreDeleteWithoutAnEdit_onlyTheNewestDeletionRestores() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "No edit between");
        long adId = deleted.advertisementId();
        long older = deletedSnapshotId(admin, adId);
        restoreAs(admin.id(), List.of(), adId, older);
        assertRestored(admin, deleted);
        deleteAdvertisement(owner, adId);
        long newer = deletedSnapshotId(admin, adId);
        assertThat(newer).isNotEqualTo(older);

        assertThatThrownBy(() -> restoreAs(admin.id(), List.of(), adId, older))
                .isInstanceOf(StaleWriteException.class);
        assertStillDeleted(deleted);

        restoreAs(admin.id(), List.of(), adId, newer);
        assertRestored(admin, deleted);
    }

    @Test
    void deleteRestoreDeleteRestore_bothCyclesSucceedWithoutDoubles() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Two cycles");
        long adId = deleted.advertisementId();
        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));
        assertRestored(admin, deleted);
        long afterFirst = version(adId);
        deleteAdvertisement(owner, adId);
        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));
        assertRestored(admin, deleted);
        assertThat(version(adId)).isGreaterThan(afterFirst);
        List<ActionType> types = actionTypes(admin, adId);
        assertThat(Collections.frequency(types, ActionType.RESTORED)).isEqualTo(2);
        assertThat(Collections.frequency(types, ActionType.DELETED)).isEqualTo(2);
    }

    @Test
    void snapshotOfTheNewestDeletion_afterAnEdit_restoresTheEditedContent() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Edited between");
        long adId = deleted.advertisementId();
        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));
        editTitle(owner, deleted, "Edited before the second deletion");
        deleteAdvertisement(owner, adId);
        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));
        assertRestored(admin, deleted);
        assertThat(database.sql("SELECT title FROM advertisement WHERE id = :id").param("id", adId).query(String.class).single())
                .isEqualTo("Edited before the second deletion");
    }

    @Test
    void moderatorDeletesAndRestores_ownerAndCreationMarkStayTheSame() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        RegisteredUser moderator = registerAndIssueApiKey("Moderator", Role.MODERATOR);
        long categoryId = createCategory(admin, "Moderated category");
        long cityId = createCity(admin, "Moderated city");
        long adId = createAdvertisement(owner, "Moderated", categoryId, cityId);
        uploadPhoto(owner, ADVERTISEMENTS + "/" + adId + "/media");
        Map<String, Object> before = database.sql("SELECT created_by, created_via FROM advertisement WHERE id = :id")
                .param("id", adId).query().singleRow();
        String keptUrl = activePhotoUrls(adId).getFirst();
        deleteAdvertisement(moderator, adId);
        Deleted deleted = new Deleted(adId, categoryId, cityId, keptUrl);

        restoreAs(moderator.id(), List.of(), adId, deletedSnapshotId(admin, adId));

        assertRestored(admin, deleted);
        Map<String, Object> after = database.sql("SELECT created_by, created_via FROM advertisement WHERE id = :id")
                .param("id", adId).query().singleRow();
        assertThat(after).isEqualTo(before);
        assertThat(((Number) before.get("created_by")).longValue()).isEqualTo(owner.id());
    }

    @Test
    void restore_afterCategoryAndCityWereSoftDeleted_bringsThemBackAssigned() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Taxons gone");
        long adId = deleted.advertisementId();
        database.sql("UPDATE taxon SET deleted_at = now() WHERE id IN (:category, :city)")
                .param("category", deleted.categoryId()).param("city", deleted.cityId()).update();

        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));

        assertRestored(admin, deleted);
        assertThat(database.sql("SELECT count(*) FROM taxon WHERE id IN (:category, :city) AND deleted_at IS NOT NULL")
                .param("category", deleted.categoryId()).param("city", deleted.cityId()).query(Long.class).single())
                .isEqualTo(2L);
    }

    @Test
    void restore_bringsBackAVideoLinkAndPhotosInTheirOrder() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        long categoryId = createCategory(admin, "Ordered category");
        long cityId = createCity(admin, "Ordered city");
        long adId = createAdvertisement(owner, "Ordered media", categoryId, cityId);
        String mediaUrl = ADVERTISEMENTS + "/" + adId + "/media";
        uploadPhoto(owner, mediaUrl);
        addVideo(owner, adId, "https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        uploadPhoto(owner, mediaUrl);
        List<Long> before = mediaIds(adId);
        assertThat(before).hasSize(3);
        deleteAdvertisement(owner, adId);

        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));

        assertThat(mediaIds(adId)).containsExactlyElementsOf(before);
    }

    @Test
    void ownerAccountDeletedAfterTheRestore_deletesTheRestoredAdvertisementToo() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser owner = registerUserAndIssueApiKey("Owner");
        Deleted deleted = deletedAdvertisement(admin, owner, "Owner leaves");
        long adId = deleted.advertisementId();
        restoreAs(admin.id(), List.of(), adId, deletedSnapshotId(admin, adId));
        assertRestored(admin, deleted);

        runAs(admin.id(), List.of(), () -> userDeleteService.delete(owner.id(), admin.id()));

        assertThat(isDeleted(adId)).isTrue();
        assertThat(database.sql("SELECT deleted_at IS NOT NULL FROM user_information WHERE id = :id")
                .param("id", owner.id()).query(Boolean.class).single()).isTrue();
    }

    /** Creates an advertisement owned by the owner, then deletes it as the owner. */
    private Deleted deletedAdvertisement(RegisteredUser admin, RegisteredUser owner, String title) throws Exception {
        return deletedAdvertisement(admin, owner, owner, title);
    }

    /** Creates an advertisement with a category, a city and two photos, removes the first photo and deletes the advertisement as the deleter. */
    private Deleted deletedAdvertisement(RegisteredUser admin, RegisteredUser owner, RegisteredUser deleter, String title) throws Exception {
        long categoryId = createCategory(admin, title + " category");
        long cityId = createCity(admin, title + " city");
        long adId = createAdvertisement(owner, title, categoryId, cityId);
        String mediaUrl = ADVERTISEMENTS + "/" + adId + "/media";
        long removedId = uploadPhoto(owner, mediaUrl);
        uploadPhoto(owner, mediaUrl);
        mockMvc.perform(delete(mediaUrl + "/" + removedId).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNoContent());
        String keptUrl = activePhotoUrls(adId).getFirst();
        deleteAdvertisement(deleter, adId);
        return new Deleted(adId, categoryId, cityId, keptUrl);
    }

    /** Checks the state a successful restore must produce, read through the REST stack and the database. */
    private void assertRestored(RegisteredUser admin, Deleted deleted) throws Exception {
        long adId = deleted.advertisementId();
        assertThat(isDeleted(adId)).isFalse();
        assertThat(taxonIds(adId)).containsExactlyInAnyOrder(deleted.categoryId(), deleted.cityId());
        assertThat(activePhotoUrls(adId)).containsExactly(deleted.keptUrl());
        mockMvc.perform(get(ADVERTISEMENTS + "/" + adId)).andExpect(status().isOk());
        assertThat(listedIds()).contains(adId);
        assertThat(listedIds("categoryIds=" + deleted.categoryId())).contains(adId);
        assertThat(listedIds("cityTaxonId=" + deleted.cityId())).contains(adId);
        String sitemap = mockMvc.perform(get("/sitemap.xml")).andReturn().getResponse().getContentAsString();
        assertThat(sitemap).contains("/ads/" + adId);
        assertThat(actionTypes(admin, adId)).contains(ActionType.RESTORED);
    }

    /** Checks that a refused restore left the advertisement deleted, its photos deleted and its categories and city cleared. */
    private void assertStillDeleted(Deleted deleted) {
        assertThat(isDeleted(deleted.advertisementId())).isTrue();
        assertThat(activePhotoUrls(deleted.advertisementId())).isEmpty();
        assertThat(taxonIds(deleted.advertisementId())).isEmpty();
    }

    private long createAdvertisement(RegisteredUser owner, String title, long categoryId, long cityId) {
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, title, "Desc", AdKind.OFFER, Set.of(categoryId), cityId, null);
        return callAs(owner.id(), List.of(), () -> advertisementSaveService.save(dto, owner.id(), ref -> null));
    }

    private void editTitle(RegisteredUser owner, Deleted advertisement, String title) throws Exception {
        String adUrl = ADVERTISEMENTS + "/" + advertisement.advertisementId();
        String etag = mockMvc.perform(get(adUrl).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        mockMvc.perform(put(adUrl).header(HttpHeaders.AUTHORIZATION, bearer(owner)).header(HttpHeaders.IF_MATCH, etag)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","description":"Desc","adKind":"OFFER","categoryIds":[%d],"cityTaxonId":%d}"""
                                .formatted(title, advertisement.categoryId(), advertisement.cityId())))
                .andExpect(status().isOk());
    }

    private void deleteAdvertisement(RegisteredUser owner, long adId) throws Exception {
        String adUrl = ADVERTISEMENTS + "/" + adId;
        String etag = mockMvc.perform(get(adUrl).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        mockMvc.perform(delete(adUrl).header(HttpHeaders.AUTHORIZATION, bearer(owner)).header(HttpHeaders.IF_MATCH, etag))
                .andExpect(status().isNoContent());
    }

    private long uploadPhoto(RegisteredUser owner, String mediaUrl) throws Exception {
        String json = mockMvc.perform(multipart(mediaUrl)
                        .file(new MockMultipartFile("files", "pic.png", "image/png", PNG_BYTES))
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$[0].id")).longValue();
    }

    /** The snapshot id of the newest DELETED history entry, read as a privileged viewer. */
    private long deletedSnapshotId(RegisteredUser admin, long adId) {
        return auditQueryService.getEntityActivity(admin.id(), EntityType.ADVERTISEMENT, adId).stream()
                .filter(item -> item.actionType() == ActionType.DELETED)
                .findFirst().orElseThrow().snapshotId();
    }

    private List<ActionType> actionTypes(RegisteredUser admin, long adId) {
        return auditQueryService.getEntityActivity(admin.id(), EntityType.ADVERTISEMENT, adId).stream()
                .map(item -> item.actionType())
                .toList();
    }

    private List<Long> listedIds() throws Exception {
        return listedIds("");
    }

    private List<Long> listedIds(String query) throws Exception {
        String json = mockMvc.perform(get(ADVERTISEMENTS + (query.isEmpty() ? "" : "?" + query))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    private boolean isDeleted(long adId) {
        return database.sql("SELECT deleted_at IS NOT NULL FROM advertisement WHERE id = :id")
                .param("id", adId).query(Boolean.class).single();
    }

    private List<String> activePhotoUrls(long adId) {
        return database.sql("SELECT url FROM attachment WHERE entity_type = 'ADVERTISEMENT' AND entity_id = :id AND deleted_at IS NULL ORDER BY id")
                .param("id", adId).query(String.class).list();
    }

    private List<Long> taxonIds(long adId) {
        return database.sql("SELECT taxon_id FROM taxon_assignment WHERE entity_type = 'ADVERTISEMENT' AND entity_id = :id ORDER BY taxon_id")
                .param("id", adId).query(Long.class).list();
    }

    private List<Long> mediaIds(long adId) throws Exception {
        String json = mockMvc.perform(get(ADVERTISEMENTS + "/" + adId + "/media")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    private long addVideo(RegisteredUser owner, long adId, String url) throws Exception {
        String json = mockMvc.perform(post(ADVERTISEMENTS + "/" + adId + "/media/videos")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"%s\"}".formatted(url)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private long version(long adId) {
        return database.sql("SELECT version FROM advertisement WHERE id = :id").param("id", adId).query(Long.class).single();
    }

    private void restoreAs(long actingUserId, Collection<? extends GrantedAuthority> authorities, long adId, long snapshotId) {
        runAs(actingUserId, authorities, () -> restoreService.restore(adId, snapshotId, actingUserId));
    }
}
