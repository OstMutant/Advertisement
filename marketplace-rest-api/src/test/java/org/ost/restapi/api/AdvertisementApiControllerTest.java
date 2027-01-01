package org.ost.restapi.api;

import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.services.AdvertisementDisplayEnrichmentService;
import org.ost.orchestrator.services.AdvertisementReadService;
import org.ost.orchestrator.services.AdvertisementSaveService;
import org.ost.orchestrator.services.SnapshotRestoreService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.platform.advertisement.dto.AdvertisementFilterDto;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.EntityType;
import org.ost.restapi.api.audit.ActivityHistorySupport;
import org.ost.restapi.api.patch.MergePatchSupport;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.authenticateAs;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.clearAuthentication;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.mockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fast MockMvc contract tests for {@link AdvertisementApiController} -- mocked orchestrator services, no DB. */
@ExtendWith(MockitoExtension.class)
class AdvertisementApiControllerTest {

    private static final Long ACTOR_ID = 10L;
    private static final String VALID_CREATE_BODY = """
            {"title":"Title","description":"Desc","adKind":"OFFER","categoryIds":[1]}""";

    @Mock private AdvertisementSaveService saveService;
    @Mock private AdvertisementReadService readService;
    @Mock private AdvertisementDisplayEnrichmentService enrichmentService;
    @Mock private UserProfileService userProfileService;
    @Mock private ActivityHistorySupport activityHistorySupport;
    @Mock private SnapshotRestoreService snapshotRestoreService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = mockMvc(new AdvertisementApiController(saveService, readService, enrichmentService, userProfileService,
                activityHistorySupport, snapshotRestoreService,
                new MergePatchSupport(Validation.buildDefaultValidatorFactory().getValidator())));
        authenticateAs(ACTOR_ID);
        lenient().when(userProfileService.resolveAdsPageSize(any())).thenReturn(20);
        lenient().when(enrichmentService.enrichWithCategoryAndCity(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichWithActor(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichWithMedia(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichSingle(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichWithCategoriesAndCity(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichWithActorInfo(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(enrichmentService.enrichWithMediaSummary(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        clearAuthentication();
    }

    // ── create — positive ──────────────────────────────────────────────────

    @Test
    void create_validBody_savesThenReturnsFreshCopy() throws Exception {
        AdvertisementInfoDto saved = AdvertisementInfoDto.builder().id(100L).title("Title").build();
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(100L);
        when(readService.findById(100L)).thenReturn(Optional.of(saved));

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100));
    }

    // ── create — negative (400 bean validation) ─────────────────────────────

    @Test
    void create_blankTitle_returns400WithFieldError() throws Exception {
        String body = """
                {"title":"","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists());
    }

    @Test
    void create_missingAdKind_returns400WithFieldError() throws Exception {
        String body = """
                {"title":"Title","description":"Desc"}""";

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.adKind").exists());
    }

    @Test
    void create_descriptionOverRawMaxLength_returns400() throws Exception {
        String tooLong = "x".repeat(AdvertisementSaveDto.DESCRIPTION_RAW_MAX_LENGTH + 1);
        String body = """
                {"title":"Title","description":"%s","adKind":"OFFER"}""".formatted(tooLong);

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.description").exists());
    }

    @Test
    void create_tooManyCategoryIds_returns400() throws Exception {
        String ids = "[1,2,3,4,5,6,7,8,9,10,11]";
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER","categoryIds":%s}""".formatted(ids);

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.categoryIds").exists());
    }

    // ── list — positive ──────────────────────────────────────────────────

    @Test
    void list_delegatesToReadServiceAndSetsTotalCountHeader() throws Exception {
        AdvertisementInfoDto info = AdvertisementInfoDto.builder().id(1L).build();
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(readService.getFiltered(eq(filter), eq(0), eq(20), eq(Sort.by(Sort.Direction.DESC, "updatedAt", "createdAt", "id")))).thenReturn(List.of(info));
        when(readService.count(eq(filter))).thenReturn(1);
        when(enrichmentService.enrichWithCategoriesAndCity(any(), any())).thenAnswer(inv -> inv.<List<AdvertisementInfoDto>>getArgument(0).stream()
                .map(ad -> ad.toBuilder().categoryIds(Set.of(3L)).categoryNames(List.of("Tools")).cityTaxonId(4L).cityName("Kyiv").build())
                .toList());
        when(enrichmentService.enrichWithActorInfo(any())).thenAnswer(inv -> inv.<List<AdvertisementInfoDto>>getArgument(0).stream()
                .map(ad -> ad.toBuilder().createdByUserName("Author").createdByUserEmail("author@example.com").build())
                .toList());
        when(enrichmentService.enrichWithMediaSummary(any())).thenAnswer(inv -> inv.<List<AdvertisementInfoDto>>getArgument(0).stream()
                .map(ad -> ad.toBuilder().mediaUrl("http://storage/a.png").mediaContentType("image/png").mediaCount(2).build())
                .toList());

        mockMvc.perform(get("/api/advertisements"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].categoryIds[0]").value(3))
                .andExpect(jsonPath("$[0].categoryNames[0]").value("Tools"))
                .andExpect(jsonPath("$[0].cityTaxonId").value(4))
                .andExpect(jsonPath("$[0].cityName").value("Kyiv"))
                .andExpect(jsonPath("$[0].createdByUserName").value("Author"))
                .andExpect(jsonPath("$[0].createdByUserEmail").value("author@example.com"))
                .andExpect(jsonPath("$[0].mediaUrl").value("http://storage/a.png"))
                .andExpect(jsonPath("$[0].mediaContentType").value("image/png"))
                .andExpect(jsonPath("$[0].mediaCount").value(2));
    }

    @Test
    void list_withSortParam_parsesIntoSort() throws Exception {
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(readService.getFiltered(eq(filter), eq(0), eq(20), eq(Sort.by(Sort.Direction.DESC, "createdAt", "id")))).thenReturn(List.of());
        when(readService.count(eq(filter))).thenReturn(0);

        mockMvc.perform(get("/api/advertisements").param("sort", "createdAt,desc")).andExpect(status().isOk());

        verify(readService).getFiltered(eq(filter), eq(0), eq(20), eq(Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }

    @Test
    void list_pageSizeComesFromCallersSavedSettings_urlSizeParamIsIgnored() throws Exception {
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(userProfileService.resolveAdsPageSize(ACTOR_ID)).thenReturn(50);
        when(readService.getFiltered(eq(filter), eq(0), eq(50), any())).thenReturn(List.of());
        when(readService.count(eq(filter))).thenReturn(0);

        // "size=5" in the URL must have no effect -- there is no such request parameter anymore.
        mockMvc.perform(get("/api/advertisements").param("size", "5")).andExpect(status().isOk());

        verify(readService).getFiltered(eq(filter), eq(0), eq(50), any());
    }

    @Test
    void list_anonymousCaller_usesSharedDefaultPageSize() throws Exception {
        clearAuthentication();
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(userProfileService.resolveAdsPageSize(null)).thenReturn(20);
        when(readService.getFiltered(eq(filter), eq(0), eq(20), any())).thenReturn(List.of());
        when(readService.count(eq(filter))).thenReturn(0);

        mockMvc.perform(get("/api/advertisements")).andExpect(status().isOk());

        verify(readService).getFiltered(eq(filter), eq(0), eq(20), any());
    }

    @Test
    void list_notLastPage_setsLinkHeaderWithNext() throws Exception {
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(readService.getFiltered(eq(filter), eq(0), eq(20), any())).thenReturn(List.of());
        when(readService.count(eq(filter))).thenReturn(45);

        mockMvc.perform(get("/api/advertisements"))
                .andExpect(status().isOk())
                .andExpect(header().string("Link", org.hamcrest.Matchers.containsString("/api/advertisements?page=1&size=20>; rel=\"next\"")));
    }

    @Test
    void list_emptyPage_answersEmptyArrayWithoutEnrichment() throws Exception {
        AdvertisementFilterDto filter = AdvertisementFilterDto.empty();
        when(readService.getFiltered(eq(filter), eq(0), eq(20), any())).thenReturn(List.of());
        when(readService.count(eq(filter))).thenReturn(0);

        mockMvc.perform(get("/api/advertisements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        verifyNoInteractions(enrichmentService);
    }

    // ── list — negative ──────────────────────────────────────────────────

    @Test
    void list_unknownSortField_returns400() throws Exception {
        mockMvc.perform(get("/api/advertisements").param("sort", "secretField"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_negativePage_returns400() throws Exception {
        mockMvc.perform(get("/api/advertisements").param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    // ── getById ──────────────────────────────────────────────────────────

    @Test
    void getById_found_returnsIt() throws Exception {
        AdvertisementInfoDto info = AdvertisementInfoDto.builder().id(1L).build();
        when(readService.findById(1L)).thenReturn(Optional.of(info));

        mockMvc.perform(get("/api/advertisements/1")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void getById_notFound_returns404() throws Exception {
        when(readService.findById(1L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/advertisements/1")).andExpect(status().isNotFound());
    }

    // ── history ──────────────────────────────────────────────────────────

    @Test
    void history_delegatesToSupport() throws Exception {
        when(activityHistorySupport.history(ACTOR_ID, EntityType.ADVERTISEMENT, 7L)).thenReturn(List.of());

        mockMvc.perform(get("/api/advertisements/7/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void historySnapshot_unknown_returnsNotFound() throws Exception {
        when(activityHistorySupport.snapshot(eq(ACTOR_ID), eq(EntityType.ADVERTISEMENT), eq(7L), eq(5L), eq(AdvertisementSnapshotDto.class)))
                .thenThrow(new java.util.NoSuchElementException("Snapshot 5 not found"));

        mockMvc.perform(get("/api/advertisements/7/history/5")).andExpect(status().isNotFound());
    }

    // ── update ──────────────────────────────────────────────────────────

    @Test
    void update_idComesFromPath_versionComesFromIfMatchHeader() throws Exception {
        AdvertisementInfoDto saved = AdvertisementInfoDto.builder().id(1L).build();
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(1L);
        when(readService.findById(1L)).thenReturn(Optional.of(saved));
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(put("/api/advertisements/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(saveService).save(eq(new AdvertisementSaveDto(1L, "Title", "Desc", AdKind.OFFER, null, null, 0L)), eq(ACTOR_ID), any());
    }

    @Test
    void update_notFound_returns404() throws Exception {
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenThrow(new java.util.NoSuchElementException());
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(put("/api/advertisements/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void update_staleVersion_returns412() throws Exception {
        when(saveService.save(any(), eq(ACTOR_ID), any()))
                .thenThrow(new StaleWriteException("stale"));
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(put("/api/advertisements/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void update_notOwner_returns403() throws Exception {
        when(saveService.save(any(), eq(ACTOR_ID), any()))
                .thenThrow(new AccessDeniedException("not the owner"));
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(put("/api/advertisements/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    // ── patch ───────────────────────────────────────────────────────────

    private static final AdvertisementSnapshotDto CURRENT = new AdvertisementSnapshotDto("Title", "Desc", AdKind.OFFER,
            List.of(1L, 2L), 5L, null, AdvertisementSnapshotDto.SCHEMA_VERSION);

    private AdvertisementSaveDto patchAndCaptureSave(String body) throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(1L);
        when(readService.findById(1L)).thenReturn(Optional.of(AdvertisementInfoDto.builder().id(1L).build()));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content(body))
                .andExpect(status().isOk());

        ArgumentCaptor<AdvertisementSaveDto> captor = ArgumentCaptor.forClass(AdvertisementSaveDto.class);
        verify(saveService).save(captor.capture(), eq(ACTOR_ID), any());
        return captor.getValue();
    }

    @Test
    void patch_emptyPatch_keepsEverythingAndSendsIfMatchVersion() throws Exception {
        AdvertisementSaveDto dto = patchAndCaptureSave("{}");

        assertEquals(new AdvertisementSaveDto(1L, "Title", "Desc", AdKind.OFFER, Set.of(1L, 2L), 5L, 4L), dto);
    }

    @Test
    void patch_cityTaxonIdValue_changesOnlyIt() throws Exception {
        AdvertisementSaveDto dto = patchAndCaptureSave("{\"cityTaxonId\":9}");

        assertEquals(new AdvertisementSaveDto(1L, "Title", "Desc", AdKind.OFFER, Set.of(1L, 2L), 9L, 4L), dto);
    }

    @Test
    void patch_cityTaxonIdNull_clearsIt() throws Exception {
        AdvertisementSaveDto dto = patchAndCaptureSave("{\"cityTaxonId\":null}");

        assertNull(dto.cityTaxonId());
        assertEquals(Set.of(1L, 2L), Set.copyOf(dto.categoryIds()));
    }

    @Test
    void patch_categoryIdsValue_replacesWholeList() throws Exception {
        AdvertisementSaveDto dto = patchAndCaptureSave("{\"categoryIds\":[7]}");

        assertEquals(Set.of(7L), Set.copyOf(dto.categoryIds()));
        assertEquals(5L, dto.cityTaxonId());
    }

    @Test
    void patch_categoryIdsNull_clearsList() throws Exception {
        AdvertisementSaveDto dto = patchAndCaptureSave("{\"categoryIds\":null}");

        assertTrue(dto.categoryIds() == null || dto.categoryIds().isEmpty());
    }

    @Test
    void patch_plainJsonContentType_isAccepted() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(1L);
        when(readService.findById(1L)).thenReturn(Optional.of(AdvertisementInfoDto.builder().id(1L).build()));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void patch_titleNull_returns400WithFieldError() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{\"title\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists());
        verify(saveService, never()).save(any(), any(), any());
    }

    @Test
    void patch_unknownMember_returns400() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{\"cityTaxonID\":9}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patch_missingIfMatch_returns400() throws Exception {
        mockMvc.perform(patch("/api/advertisements/1")
                        .contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patch_unknownId_returns404() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patch_staleVersion_returns412() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenThrow(new StaleWriteException("stale"));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void patch_notOwner_returns403() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenThrow(new AccessDeniedException("not the owner"));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void patch_textPlain_returns415() throws Exception {
        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType(MediaType.TEXT_PLAIN).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    // ── delete ──────────────────────────────────────────────────────────

    @Test
    void delete_delegatesToSaveService() throws Exception {
        mockMvc.perform(delete("/api/advertisements/1").header("If-Match", "\"0\"")).andExpect(status().isNoContent());

        verify(saveService).delete(1L, ACTOR_ID, 0L);
    }

    @Test
    void delete_notOwner_returns403() throws Exception {
        org.mockito.Mockito.doThrow(new AccessDeniedException("not the owner")).when(saveService).delete(1L, ACTOR_ID, 0L);

        mockMvc.perform(delete("/api/advertisements/1").header("If-Match", "\"0\"")).andExpect(status().isForbidden());
    }

    @Test
    void delete_staleVersion_returns412() throws Exception {
        org.mockito.Mockito.doThrow(new StaleWriteException("stale")).when(saveService).delete(1L, ACTOR_ID, 0L);

        mockMvc.perform(delete("/api/advertisements/1").header("If-Match", "\"0\"")).andExpect(status().isPreconditionFailed());
    }

    @Test
    void delete_notFound_returns404() throws Exception {
        org.mockito.Mockito.doThrow(new java.util.NoSuchElementException()).when(saveService).delete(1L, ACTOR_ID, 0L);

        mockMvc.perform(delete("/api/advertisements/1").header("If-Match", "\"0\"")).andExpect(status().isNotFound());
    }

    // ── restoreFromSnapshot ──────────────────────────────────────────────

    @Test
    void restoreFromSnapshot_delegatesAndReturnsResource() throws Exception {
        when(snapshotRestoreService.restoreAdvertisement(ACTOR_ID, 7L, 5L, 3L)).thenReturn(7L);
        when(readService.findById(7L)).thenReturn(Optional.of(AdvertisementInfoDto.builder().id(7L).title("Original").build()));

        mockMvc.perform(post("/api/advertisements/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Original"));

        verify(snapshotRestoreService).restoreAdvertisement(ACTOR_ID, 7L, 5L, 3L);
    }

    @Test
    void restoreFromSnapshot_missingIfMatch_isBadRequest() throws Exception {
        mockMvc.perform(post("/api/advertisements/7/history/5/restore")).andExpect(status().isBadRequest());
    }

    @Test
    void restoreFromSnapshot_unknownSnapshot_returnsNotFound() throws Exception {
        when(snapshotRestoreService.restoreAdvertisement(ACTOR_ID, 7L, 5L, 3L))
                .thenThrow(new NoSuchElementException("Snapshot 5 not found"));

        mockMvc.perform(post("/api/advertisements/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isNotFound());
    }

    @Test
    void restoreFromSnapshot_staleVersion_returnsPreconditionFailed() throws Exception {
        when(snapshotRestoreService.restoreAdvertisement(ACTOR_ID, 7L, 5L, 3L)).thenThrow(new StaleWriteException("stale"));

        mockMvc.perform(post("/api/advertisements/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isPreconditionFailed());
    }

    // ── write responses: ETag and locale ─────────────────────────────────

    @Test
    void create_etagHeaderEqualsReturnedVersion() throws Exception {
        AdvertisementInfoDto saved = AdvertisementInfoDto.builder().id(100L).version(7L).build();
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(100L);
        when(readService.findById(100L)).thenReturn(Optional.of(saved));

        mockMvc.perform(post("/api/advertisements").contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"7\""))
                .andExpect(jsonPath("$.version").value(7));
    }

    @Test
    void update_etagHeaderEqualsReturnedVersion() throws Exception {
        AdvertisementInfoDto saved = AdvertisementInfoDto.builder().id(1L).version(8L).build();
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(1L);
        when(readService.findById(1L)).thenReturn(Optional.of(saved));
        String body = """
                {"title":"Title","description":"Desc","adKind":"OFFER"}""";

        mockMvc.perform(put("/api/advertisements/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"8\""))
                .andExpect(jsonPath("$.version").value(8));
    }

    @Test
    void patch_etagHeaderEqualsReturnedVersion() throws Exception {
        when(saveService.findCurrentSnapshot(1L)).thenReturn(Optional.of(CURRENT));
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(1L);
        when(readService.findById(1L)).thenReturn(Optional.of(AdvertisementInfoDto.builder().id(1L).version(9L).build()));

        mockMvc.perform(patch("/api/advertisements/1").header("If-Match", "\"4\"")
                        .contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"9\""))
                .andExpect(jsonPath("$.version").value(9));
    }

    @Test
    void restoreFromSnapshot_etagHeaderEqualsReturnedVersion() throws Exception {
        when(snapshotRestoreService.restoreAdvertisement(ACTOR_ID, 7L, 5L, 3L)).thenReturn(7L);
        when(readService.findById(7L)).thenReturn(Optional.of(AdvertisementInfoDto.builder().id(7L).version(10L).build()));

        mockMvc.perform(post("/api/advertisements/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"10\""))
                .andExpect(jsonPath("$.version").value(10));
    }

    @Test
    void create_localeUk_returnsUkrainianNames() throws Exception {
        AdvertisementInfoDto saved = AdvertisementInfoDto.builder().id(100L).build();
        AdvertisementInfoDto ukrainian = saved.toBuilder().cityName("Київ").categoryNames(List.of("Сантехніка")).build();
        when(saveService.save(any(), eq(ACTOR_ID), any())).thenReturn(100L);
        when(readService.findById(100L)).thenReturn(Optional.of(saved));
        when(enrichmentService.enrichSingle(any(), eq(Locale.forLanguageTag("uk")))).thenReturn(ukrainian);

        mockMvc.perform(post("/api/advertisements").param("locale", "uk")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cityName").value("Київ"))
                .andExpect(jsonPath("$.categoryNames[0]").value("Сантехніка"));
    }
}
