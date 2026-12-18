package org.ost.restapi.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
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
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.model.SupportedLocales;
import org.ost.restapi.api.audit.ActivityHistorySupport;
import org.ost.restapi.api.concurrency.ETagUtil;
import org.ost.restapi.api.paging.PagedResponseBuilder;
import org.ost.restapi.api.paging.SortQueryParser;
import org.ost.restapi.api.patch.MergePatchSupport;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;

/** Advertisement CRUD: reads are public except history, writes need bearer authentication. */
@RestController
@RequestMapping("/api/advertisements")
@RequiredArgsConstructor
public class AdvertisementApiController {

    private static final String WRITE_PERMISSION = "the owner of the advertisement, an administrator or a moderator may call it.";

    // Mirrors the UI sort set in AdvertisementSortMeta; this module cannot import it.
    private static final Set<String> SORTABLE_FIELDS = Set.of(
            AdvertisementInfoDto.Fields.title, AdvertisementInfoDto.Fields.createdAt, AdvertisementInfoDto.Fields.updatedAt);

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, AdvertisementInfoDto.Fields.updatedAt, AdvertisementInfoDto.Fields.createdAt);

    private final AdvertisementSaveService saveService;
    private final AdvertisementReadService readService;
    private final AdvertisementDisplayEnrichmentService enrichmentService;
    private final UserProfileService userProfileService;
    private final ActivityHistorySupport activityHistorySupport;
    private final SnapshotRestoreService snapshotRestoreService;
    private final MergePatchSupport mergePatchSupport;

    @Operation(operationId = "createAdvertisement", summary = "Create an advertisement", description = "categoryIds come from GET /api/taxons?type=CATEGORY, cityTaxonId from GET /api/taxons?type=CITY. A delegated access pass may create a limited number of advertisements per account a day.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = @ExampleObject(value = """
            {
              "title": "Plumbing services",
              "description": "Fast and reliable plumbing",
              "adKind": "OFFER",
              "categoryIds": [1],
              "cityTaxonId": 5
            }""")))
    @ApiResponse(responseCode = "429", description = "Write limit or daily limit of the pass reached")
    @PostMapping
    @SecurityRequirement(name = "bearerKey")
    public ResponseEntity<AdvertisementInfoDto> create(@AuthenticationPrincipal Long actorId, @RequestBody @Valid AdvertisementWriteRequest request,
            @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale) {
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, request.title(), request.description(),
                request.adKind(), request.categoryIds(), request.cityTaxonId(), null);
        Long id = saveService.save(dto, actorId, ref -> null);
        AdvertisementInfoDto created = enrichmentService.enrichSingle(readService.findById(id).orElseThrow(), Locale.forLanguageTag(locale));
        return ETagUtil.withVersion(ResponseEntity.status(HttpStatus.CREATED), created.getVersion()).body(created);
    }

    @Operation(operationId = "listAdvertisements", summary = "List/filter/sort advertisements", description = "size is not caller-supplied -- it comes from the caller's saved settings (PATCH /api/users/me/settings), or the shared default for anonymous callers. Default order when sort is omitted: most recently changed first, then most recently created, then id.")
    @GetMapping
    public ResponseEntity<List<AdvertisementInfoDto>> list(@AuthenticationPrincipal Long actorId,
            @ModelAttribute @Valid AdvertisementFilterDto filter, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(required = false) String sort, @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale,
            HttpServletRequest httpRequest) {
        int size = userProfileService.resolveAdsPageSize(actorId);
        Sort sortObj = SortQueryParser.parse(sort, SORTABLE_FIELDS, DEFAULT_SORT);
        List<AdvertisementInfoDto> items = readService.getFiltered(filter, page, size, sortObj);
        if (!items.isEmpty()) {
            items = enrichmentService.enrichWithCategoriesAndCity(items, Locale.forLanguageTag(locale));
            items = enrichmentService.enrichWithActorInfo(items);
            items = enrichmentService.enrichWithMediaSummary(items);
        }
        int total = readService.count(filter);
        return PagedResponseBuilder.build(httpRequest, page, size, total, items);
    }

    @Operation(operationId = "getAdvertisement", summary = "Get one advertisement by id",
            description = "Public. Returns one advertisement with its ETag, the version to send back via If-Match on update or delete. 404 when the id is unknown.")
    @ApiResponse(responseCode = "200", headers = @Header(name = "ETag", description = "Version to send back via If-Match on update/delete"))
    @GetMapping("/{id}")
    public ResponseEntity<AdvertisementInfoDto> getById(@PathVariable Long id, @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale) {
        AdvertisementInfoDto ad = enrichmentService.enrichSingle(readService.findById(id).orElseThrow(NoSuchElementException::new), Locale.forLanguageTag(locale));
        return ETagUtil.withVersion(ResponseEntity.ok(), ad.getVersion()).body(ad);
    }

    @Operation(operationId = "getAdvertisementHistory", summary = "List an advertisement's change history",
            description = "Newest first. Administrators and moderators see every entry; anyone else sees only the entries they authored.")
    @GetMapping("/{id}/history")
    @SecurityRequirement(name = "bearerKey")
    public List<ActivityHistorySupport.HistoryEntryResponse> history(@AuthenticationPrincipal @NonNull Long actorId, @PathVariable @NonNull Long id) {
        return activityHistorySupport.history(actorId, EntityType.ADVERTISEMENT, id);
    }

    @Operation(operationId = "getAdvertisementHistorySnapshot", summary = "Get one recorded state of an advertisement",
            description = "Returns the recorded state and its version, for a restoring update (PUT with If-Match). " + ActivityHistorySupport.SNAPSHOT_REFUSALS)
    @GetMapping("/{id}/history/{snapshotId}")
    @SecurityRequirement(name = "bearerKey")
    public ActivityHistorySupport.SnapshotResponse historySnapshot(@AuthenticationPrincipal @NonNull Long actorId,
            @PathVariable @NonNull Long id, @PathVariable @NonNull Long snapshotId) {
        return activityHistorySupport.snapshot(actorId, EntityType.ADVERTISEMENT, id, snapshotId, AdvertisementSnapshotDto.class);
    }

    @Operation(operationId = "updateAdvertisement", summary = "Update an advertisement", description = "If-Match must carry the version from the last GET response's ETag; " + WRITE_PERMISSION)
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = @ExampleObject(value = """
            {
              "title": "Plumbing services",
              "description": "Fast and reliable plumbing, now weekends too",
              "adKind": "OFFER",
              "categoryIds": [1],
              "cityTaxonId": 5
            }""")))
    @ApiResponse(responseCode = "429", description = "Write limit reached")
    @PutMapping("/{id}")
    @SecurityRequirement(name = "bearerKey")
    public ResponseEntity<AdvertisementInfoDto> update(@AuthenticationPrincipal Long actorId, @PathVariable Long id,
            @RequestBody @Valid AdvertisementWriteRequest request,
            @Parameter(description = "Version from the last GET response's ETag") @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale) {
        return saveExisting(actorId, id, request, ETagUtil.requireIfMatch(ifMatch), Locale.forLanguageTag(locale));
    }

    @Operation(operationId = "patchAdvertisement", summary = "Partially update an advertisement",
            description = "JSON Merge Patch (RFC 7396): send only the fields to change. A field left out keeps its value; null clears categoryIds or cityTaxonId; null on title, description or adKind is 400. categoryIds is replaced as a whole. An unknown field is 400. If-Match must carry the version from the last GET response's ETag (412 when stale); " + WRITE_PERMISSION)
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = {
            @Content(mediaType = "application/merge-patch+json", schema = @Schema(implementation = AdvertisementWriteRequest.class),
                    examples = @ExampleObject(value = "{\"cityTaxonId\": 5}")),
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AdvertisementWriteRequest.class),
                    examples = @ExampleObject(value = "{\"cityTaxonId\": 5}"))})
    @ApiResponse(responseCode = "429", description = "Write limit reached")
    @PatchMapping(value = "/{id}", consumes = {"application/merge-patch+json", MediaType.APPLICATION_JSON_VALUE})
    @SecurityRequirement(name = "bearerKey")
    public ResponseEntity<AdvertisementInfoDto> patch(@AuthenticationPrincipal Long actorId, @PathVariable Long id,
            @RequestBody JsonNode patch,
            @Parameter(description = "Version from the last GET response's ETag") @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale) {
        Long version = ETagUtil.requireIfMatch(ifMatch);
        AdvertisementSnapshotDto current = saveService.findCurrentSnapshot(id).orElseThrow(NoSuchElementException::new);
        AdvertisementWriteRequest merged = mergePatchSupport.apply(AdvertisementWriteRequest.from(current), patch, AdvertisementWriteRequest.class);
        return saveExisting(actorId, id, merged, version, Locale.forLanguageTag(locale));
    }

    @Operation(operationId = "restoreAdvertisementFromSnapshot", summary = "Restore an advertisement to a recorded state",
            description = "Returns the advertisement to the recorded state through the normal save path (same permissions and validation as an update). If-Match carries the current version. The gallery returns to the recorded gallery when the snapshot has one and is left unchanged otherwise. " + ActivityHistorySupport.SNAPSHOT_REFUSALS + " 412 when the version is stale.")
    @ApiResponse(responseCode = "429", description = "Write limit reached")
    @PostMapping("/{id}/history/{snapshotId}/restore")
    @SecurityRequirement(name = "bearerKey")
    public ResponseEntity<AdvertisementInfoDto> restoreFromSnapshot(@AuthenticationPrincipal @NonNull Long actorId, @PathVariable @NonNull Long id,
            @PathVariable @NonNull Long snapshotId,
            @Parameter(description = "Current version from the last GET response's ETag") @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @RequestParam(defaultValue = SupportedLocales.DEFAULT_TAG) String locale) {
        Long savedId = snapshotRestoreService.restoreAdvertisement(actorId, id, snapshotId, ETagUtil.requireIfMatch(ifMatch));
        AdvertisementInfoDto restored = enrichmentService.enrichSingle(readService.findById(savedId).orElseThrow(), Locale.forLanguageTag(locale));
        return ETagUtil.withVersion(ResponseEntity.ok(), restored.getVersion()).body(restored);
    }

    @Operation(operationId = "deleteAdvertisement", summary = "Delete an advertisement", description = "If-Match must carry the version from the last GET response's ETag; " + WRITE_PERMISSION + " A delegated access pass may delete a limited number of advertisements per account a day.")
    @ApiResponse(responseCode = "429", description = "Write limit or daily limit of the pass reached")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerKey")
    public void delete(@AuthenticationPrincipal Long actorId, @PathVariable Long id,
            @Parameter(description = "Version from the last GET response's ETag") @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch) {
        saveService.delete(id, actorId, ETagUtil.requireIfMatch(ifMatch));
    }

    private ResponseEntity<AdvertisementInfoDto> saveExisting(Long actorId, Long id, AdvertisementWriteRequest request, Long version, Locale locale) {
        AdvertisementSaveDto dto = new AdvertisementSaveDto(id, request.title(), request.description(),
                request.adKind(), request.categoryIds(), request.cityTaxonId(), version);
        Long savedId = saveService.save(dto, actorId, ref -> null);
        AdvertisementInfoDto saved = enrichmentService.enrichSingle(readService.findById(savedId).orElseThrow(), locale);
        return ETagUtil.withVersion(ResponseEntity.ok(), saved.getVersion()).body(saved);
    }

    /** Caller-writable fields for both create and update -- id/version are server-managed (path variable / If-Match header), never client-supplied here. */
    public record AdvertisementWriteRequest(
            @NotBlank @Size(min = 1, max = AdvertisementSaveDto.TITLE_MAX_LENGTH) String title,
            @NotBlank @Size(max = AdvertisementSaveDto.DESCRIPTION_RAW_MAX_LENGTH) String description,
            @NotNull AdKind adKind,
            @Size(max = AdvertisementSaveDto.CATEGORY_MAX_COUNT) Set<Long> categoryIds,
            Long cityTaxonId
    ) {

        static AdvertisementWriteRequest from(AdvertisementSnapshotDto snapshot) {
            return new AdvertisementWriteRequest(snapshot.title(), snapshot.description(), snapshot.adKind(),
                    Set.copyOf(snapshot.categoryIds()), snapshot.cityTaxonId());
        }
    }
}
