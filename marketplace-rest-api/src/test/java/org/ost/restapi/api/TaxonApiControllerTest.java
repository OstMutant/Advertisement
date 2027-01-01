package org.ost.restapi.api;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.services.SnapshotRestoreService;
import org.ost.orchestrator.services.TaxonCatalogService;
import org.ost.platform.taxon.dto.TaxonDto;
import org.ost.platform.taxon.dto.TaxonSnapshotDto;
import org.ost.platform.taxon.dto.TaxonTranslationDto;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.EntityType;
import org.ost.restapi.api.audit.ActivityHistorySupport;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.authenticateAs;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.clearAuthentication;
import static org.ost.restapi.api.support.RestApiMockMvcTestSupport.mockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fast MockMvc contract tests for {@link TaxonApiController} -- mocked orchestrator services, no DB. */
@ExtendWith(MockitoExtension.class)
class TaxonApiControllerTest {

    private static final Long ACTOR_ID = 10L;

    @Mock private TaxonCatalogService taxonCatalogService;
    @Mock private ActivityHistorySupport activityHistorySupport;
    @Mock private SnapshotRestoreService snapshotRestoreService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = mockMvc(new TaxonApiController(taxonCatalogService, activityHistorySupport, snapshotRestoreService));
        authenticateAs(ACTOR_ID);
    }

    @AfterEach
    void tearDown() {
        clearAuthentication();
    }

    // ── create — positive ──────────────────────────────────────────────────

    @Test
    void create_convertsTranslationListToLocaleMap() throws Exception {
        TaxonDto created = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name("Plumbing").description("Plumbing services").build();
        Map<Locale, TaxonTranslationDto> expected = Map.of(Locale.ENGLISH,
                TaxonTranslationDto.builder().locale("en").name("Plumbing").description("Plumbing services").build());
        when(taxonCatalogService.create(TaxonType.CATEGORY, expected, ACTOR_ID)).thenReturn(1L);
        when(taxonCatalogService.findById(1L, Locale.ENGLISH)).thenReturn(Optional.of(created));
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(post("/api/taxons").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    // ── create — negative ──────────────────────────────────────────────────

    @Test
    void create_incompleteTranslations_returns400() throws Exception {
        when(taxonCatalogService.create(any(), any(), eq(ACTOR_ID)))
                .thenThrow(new IllegalArgumentException("Translation for locale 'uk' is missing or incomplete"));
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(post("/api/taxons").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Translation for locale 'uk' is missing or incomplete"));
    }

    @Test
    void create_nameOfMaxLength_isAccepted() throws Exception {
        String name = "x".repeat(TaxonTranslationDto.NAME_MAX_LENGTH);
        stubCreateOf(name, "Plumbing services");

        postCreate(name, "Plumbing services").andExpect(status().isCreated());
    }

    @Test
    void create_nameBeyondMaxLength_returns400() throws Exception {
        postCreate("x".repeat(TaxonTranslationDto.NAME_MAX_LENGTH + 1), "Plumbing services").andExpect(status().isBadRequest());
    }

    @Test
    void create_descriptionOfMaxLength_isAccepted() throws Exception {
        String description = "x".repeat(TaxonTranslationDto.DESCRIPTION_MAX_LENGTH);
        stubCreateOf("Plumbing", description);

        postCreate("Plumbing", description).andExpect(status().isCreated());
    }

    @Test
    void create_descriptionBeyondMaxLength_returns400() throws Exception {
        postCreate("Plumbing", "x".repeat(TaxonTranslationDto.DESCRIPTION_MAX_LENGTH + 1)).andExpect(status().isBadRequest());
    }

    private void stubCreateOf(String name, String description) {
        Map<Locale, TaxonTranslationDto> translations = Map.of(Locale.ENGLISH,
                TaxonTranslationDto.builder().locale("en").name(name).description(description).build());
        TaxonDto created = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name(name).description(description).build();
        when(taxonCatalogService.create(TaxonType.CATEGORY, translations, ACTOR_ID)).thenReturn(1L);
        when(taxonCatalogService.findById(1L, Locale.ENGLISH)).thenReturn(Optional.of(created));
    }

    private ResultActions postCreate(String name, String description) throws Exception {
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"%s","description":"%s"}]}""".formatted(name, description);
        return mockMvc.perform(post("/api/taxons").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void create_nonPrivilegedActor_returns403() throws Exception {
        when(taxonCatalogService.create(any(), any(), eq(ACTOR_ID))).thenThrow(new AccessDeniedException("not privileged"));
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(post("/api/taxons").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    // ── list ──────────────────────────────────────────────────────────

    @Test
    void list_delegatesToServiceAndSetsTotalCountHeader() throws Exception {
        TaxonDto taxon = TaxonDto.builder().id(1L).type(TaxonType.CITY).name("Kyiv").description("").build();
        when(taxonCatalogService.getAllByType(eq(TaxonType.CITY), eq(Locale.forLanguageTag("uk"))))
                .thenReturn(List.of(taxon));

        mockMvc.perform(get("/api/taxons").param("type", "CITY").param("locale", "uk"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"));
    }

    @Test
    void list_omittedType_mergesCategoriesAndCities() throws Exception {
        TaxonDto category = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name("Plumbing").description("").build();
        TaxonDto city = TaxonDto.builder().id(2L).type(TaxonType.CITY).name("Kyiv").description("").build();
        when(taxonCatalogService.getAllByType(eq(TaxonType.CATEGORY), eq(Locale.ENGLISH)))
                .thenReturn(List.of(category));
        when(taxonCatalogService.getAllByType(eq(TaxonType.CITY), eq(Locale.ENGLISH)))
                .thenReturn(List.of(city));

        mockMvc.perform(get("/api/taxons"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "2"))
                .andExpect(jsonPath("$[0].name").value("Plumbing"))
                .andExpect(jsonPath("$[1].name").value("Kyiv"));
    }

    // ── getById ──────────────────────────────────────────────────────────

    @Test
    void getById_notFound_returns404() throws Exception {
        when(taxonCatalogService.findById(eq(1L), eq(Locale.ENGLISH))).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/taxons/1")).andExpect(status().isNotFound());
    }

    @Test
    void getById_missingTranslation_fallsBackToEnglish() throws Exception {
        TaxonDto taxon = TaxonDto.builder().id(1L).type(TaxonType.CITY).name("Kyiv").description("").build();
        when(taxonCatalogService.findById(eq(1L), eq(Locale.forLanguageTag("de")))).thenReturn(Optional.of(taxon));

        mockMvc.perform(get("/api/taxons/1").param("locale", "de"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kyiv"));
    }

    // ── history ──────────────────────────────────────────────────────────

    @Test
    void history_delegatesToSupport() throws Exception {
        when(activityHistorySupport.history(ACTOR_ID, EntityType.TAXON, 7L)).thenReturn(List.of());

        mockMvc.perform(get("/api/taxons/7/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void historySnapshot_unknown_returnsNotFound() throws Exception {
        when(activityHistorySupport.snapshot(eq(ACTOR_ID), eq(EntityType.TAXON), eq(7L), eq(5L), eq(TaxonSnapshotDto.class)))
                .thenThrow(new java.util.NoSuchElementException("Snapshot 5 not found"));

        mockMvc.perform(get("/api/taxons/7/history/5")).andExpect(status().isNotFound());
    }

    // ── update ──────────────────────────────────────────────────────────

    @Test
    void update_staleVersion_returns412() throws Exception {
        doThrow(new StaleWriteException("stale")).when(taxonCatalogService)
                .update(eq(1L), any(), eq(ACTOR_ID), eq(0L));
        String body = """
                {"translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(put("/api/taxons/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isPreconditionFailed());
    }

    // ── delete ──────────────────────────────────────────────────────────

    @Test
    void softDelete_delegatesToService() throws Exception {
        mockMvc.perform(delete("/api/taxons/1").header("If-Match", "\"0\"")).andExpect(status().isNoContent());

        verify(taxonCatalogService).softDelete(1L, ACTOR_ID, 0L);
    }

    @Test
    void softDelete_nonPrivilegedActor_returns403() throws Exception {
        doThrow(new AccessDeniedException("not privileged")).when(taxonCatalogService).softDelete(1L, ACTOR_ID, 0L);

        mockMvc.perform(delete("/api/taxons/1").header("If-Match", "\"0\"")).andExpect(status().isForbidden());
    }

    // ── restore ──────────────────────────────────────────────────────────

    @Test
    void restoreTaxon_returnsRestoredTaxon() throws Exception {
        TaxonDto taxon = TaxonDto.builder().id(7L).type(TaxonType.CATEGORY).name("Plumbing").description("").build();
        when(taxonCatalogService.findById(7L, Locale.ENGLISH)).thenReturn(Optional.of(taxon));

        mockMvc.perform(post("/api/taxons/7/restore"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));

        verify(taxonCatalogService).restore(7L, ACTOR_ID);
    }

    @Test
    void restoreTaxon_unknown_returnsNotFound() throws Exception {
        doThrow(new NoSuchElementException("Taxon 7 not found")).when(taxonCatalogService).restore(7L, ACTOR_ID);

        mockMvc.perform(post("/api/taxons/7/restore")).andExpect(status().isNotFound());
    }

    @Test
    void restoreTaxon_notDeleted_returnsConflict() throws Exception {
        doThrow(new TaxonNotDeletedException("Taxon 7 is not deleted")).when(taxonCatalogService).restore(7L, ACTOR_ID);

        mockMvc.perform(post("/api/taxons/7/restore")).andExpect(status().isConflict());
    }

    // ── restoreFromSnapshot ──────────────────────────────────────────────

    @Test
    void restoreFromSnapshot_delegatesAndReturnsResource() throws Exception {
        TaxonDto taxon = TaxonDto.builder().id(7L).type(TaxonType.CATEGORY).name("Plumbing").description("").build();
        when(taxonCatalogService.findById(7L, Locale.ENGLISH)).thenReturn(Optional.of(taxon));

        mockMvc.perform(post("/api/taxons/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));

        verify(snapshotRestoreService).restoreTaxon(ACTOR_ID, 7L, 5L, 3L);
    }

    @Test
    void restoreFromSnapshot_missingIfMatch_isBadRequest() throws Exception {
        mockMvc.perform(post("/api/taxons/7/history/5/restore")).andExpect(status().isBadRequest());
    }

    @Test
    void restoreFromSnapshot_unknownSnapshot_returnsNotFound() throws Exception {
        doThrow(new NoSuchElementException("Snapshot 5 not found")).when(snapshotRestoreService).restoreTaxon(ACTOR_ID, 7L, 5L, 3L);

        mockMvc.perform(post("/api/taxons/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isNotFound());
    }

    @Test
    void restoreFromSnapshot_staleVersion_returnsPreconditionFailed() throws Exception {
        doThrow(new StaleWriteException("stale")).when(snapshotRestoreService).restoreTaxon(ACTOR_ID, 7L, 5L, 3L);

        mockMvc.perform(post("/api/taxons/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isPreconditionFailed());
    }

    // ── write responses: ETag and locale ─────────────────────────────────

    @Test
    void create_etagHeaderEqualsReturnedVersion() throws Exception {
        TaxonDto created = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name("Plumbing").description("").version(4L).build();
        when(taxonCatalogService.create(any(), any(), eq(ACTOR_ID))).thenReturn(1L);
        when(taxonCatalogService.findById(1L, Locale.ENGLISH)).thenReturn(Optional.of(created));
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(post("/api/taxons").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"4\""))
                .andExpect(jsonPath("$.version").value(4));
    }

    @Test
    void update_etagHeaderEqualsReturnedVersion() throws Exception {
        TaxonDto updated = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name("Plumbing").description("").version(5L).build();
        when(taxonCatalogService.findById(1L, Locale.ENGLISH)).thenReturn(Optional.of(updated));
        String body = """
                {"translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"}]}""";

        mockMvc.perform(put("/api/taxons/1").header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"5\""))
                .andExpect(jsonPath("$.version").value(5));
    }

    @Test
    void restoreTaxon_etagHeaderEqualsReturnedVersion() throws Exception {
        TaxonDto restored = TaxonDto.builder().id(7L).type(TaxonType.CATEGORY).name("Plumbing").description("").version(6L).build();
        when(taxonCatalogService.findById(7L, Locale.ENGLISH)).thenReturn(Optional.of(restored));

        mockMvc.perform(post("/api/taxons/7/restore"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"6\""))
                .andExpect(jsonPath("$.version").value(6));
    }

    @Test
    void restoreFromSnapshot_etagHeaderEqualsReturnedVersion() throws Exception {
        TaxonDto restored = TaxonDto.builder().id(7L).type(TaxonType.CATEGORY).name("Plumbing").description("").version(2L).build();
        when(taxonCatalogService.findById(7L, Locale.ENGLISH)).thenReturn(Optional.of(restored));

        mockMvc.perform(post("/api/taxons/7/history/5/restore").header("If-Match", "\"3\""))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"2\""))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void create_localeUk_returnsUkrainianName() throws Exception {
        TaxonDto ukrainian = TaxonDto.builder().id(1L).type(TaxonType.CATEGORY).name("Сантехніка").description("").build();
        when(taxonCatalogService.create(any(), any(), eq(ACTOR_ID))).thenReturn(1L);
        when(taxonCatalogService.findById(1L, Locale.forLanguageTag("uk"))).thenReturn(Optional.of(ukrainian));
        String body = """
                {"type":"CATEGORY","translations":[{"locale":"en","name":"Plumbing","description":"Plumbing services"},{"locale":"uk","name":"Сантехніка","description":"Сантехнічні послуги"}]}""";

        mockMvc.perform(post("/api/taxons").param("locale", "uk").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Сантехніка"));
    }
}
