package org.ost.marketplace.config.seo;

import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.communication.IndexHtmlResponse;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.cache.PublicContentCache;
import org.ost.orchestrator.services.AdvertisementDisplayEnrichmentService;
import org.ost.orchestrator.services.AdvertisementReadService;
import org.ost.orchestrator.services.ProviderProfileDisplayEnrichmentService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** The metadata a crawler reads from a profile or advertisement page: the actor name as title, a preview image only for an image or a YouTube thumbnail lead, and JSON-LD that cannot leave its script element. */
@ExtendWith(MockitoExtension.class)
class OgMetaRequestListenerTest {

    private static final String BASE_URL = "https://market.test";
    private static final Instant UPDATED_AT = Instant.ofEpochSecond(1_700_000_000L);

    @Mock private AdvertisementReadService advertisementReadService;
    @Mock private AdvertisementDisplayEnrichmentService enrichmentService;
    @Mock private ProviderProfileReadService providerProfileReadService;
    @Mock private ProviderProfileDisplayEnrichmentService providerProfileEnrichmentService;
    @Mock private PublicContentCache<Long, Optional<AdvertisementInfoDto>> advertisementOgCache;
    @Mock private PublicContentCache<Long, Optional<ProviderProfileDto>> providerProfileOgCache;
    @Mock private IndexHtmlResponse response;
    @Mock private VaadinRequest request;

    private OgMetaRequestListener listener;

    @BeforeEach
    void setUp() {
        listener = new OgMetaRequestListener(advertisementReadService, enrichmentService, providerProfileReadService,
                providerProfileEnrichmentService, advertisementOgCache, providerProfileOgCache);
        ReflectionTestUtils.setField(listener, "publicBaseUrl", BASE_URL);
        when(response.getVaadinRequest()).thenReturn(request);
        lenient().when(advertisementOgCache.find(eq(5L), any())).thenAnswer(inv -> ((Function<Long, Optional<AdvertisementInfoDto>>) inv.getArgument(1)).apply(inv.getArgument(0)));
        lenient().when(providerProfileOgCache.find(eq(7L), any())).thenAnswer(inv -> ((Function<Long, Optional<ProviderProfileDto>>) inv.getArgument(1)).apply(inv.getArgument(0)));
    }

    @Test
    void providerPage_titleAndStructuredNameAreTheActorsName() {
        ProviderProfileDto bare = ProviderProfileDto.builder().id(7L).actorId(100L).kind(ProviderKind.SHOP).about("<p>About</p>").build();
        when(providerProfileReadService.findById(7L)).thenReturn(Optional.of(bare));
        when(providerProfileEnrichmentService.enrichWithActor(bare)).thenReturn(bare.toBuilder().actorName("Olena").build());

        Document document = render("/providers/7");

        assertThat(metaContents(document, "og:title")).containsExactly("Olena");
        assertThat(jsonLd(document)).contains("\"name\":\"Olena\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/providers/7", "/providers/7-olena-the-master", "/providers/7-x"})
    void providerPage_pathWithOrWithoutSlug_isTheSameProfile(String path) {
        ProviderProfileDto bare = ProviderProfileDto.builder().id(7L).actorId(100L).kind(ProviderKind.SHOP).about("<p>About</p>").build();
        when(providerProfileReadService.findById(7L)).thenReturn(Optional.of(bare));
        when(providerProfileEnrichmentService.enrichWithActor(bare)).thenReturn(bare.toBuilder().actorName("Olena").build());

        Document document = render(path);

        assertThat(metaContents(document, "og:title")).containsExactly("Olena");
    }

    @Test
    void providerPage_withoutAnActorName_fallsBackToTheKind() {
        ProviderProfileDto bare = ProviderProfileDto.builder().id(7L).actorId(100L).kind(ProviderKind.SHOP).build();
        when(providerProfileReadService.findById(7L)).thenReturn(Optional.of(bare));
        when(providerProfileEnrichmentService.enrichWithActor(bare)).thenReturn(bare);

        Document document = render("/providers/7");

        assertThat(metaContents(document, "og:title")).containsExactly("SHOP");
    }

    static Stream<Arguments> advertisementImages() {
        return Stream.of(
                arguments(named("image with a date", "https://img.test/a.jpg"), "image/jpeg", UPDATED_AT, "https://img.test/a.jpg?v=1700000000"),
                arguments(named("image whose url already has a query", "https://img.test/a.jpg?w=1"), "image/jpeg", UPDATED_AT, "https://img.test/a.jpg?w=1&v=1700000000"),
                arguments(named("image without a date", "https://img.test/a.jpg"), "image/jpeg", null, "https://img.test/a.jpg"),
                arguments(named("uploaded mp4 video", "https://img.test/a.mp4"), "video/mp4", UPDATED_AT, null),
                arguments(named("uploaded webm video", "https://img.test/a.webm"), "video/webm", UPDATED_AT, null),
                arguments(named("youtube thumbnail", "https://img.test/t.jpg"), "video/youtube", UPDATED_AT, "https://img.test/t.jpg?v=1700000000"),
                arguments(named("embedded video without an image", null), "video/embed", UPDATED_AT, null),
                arguments(named("no media", null), null, UPDATED_AT, null));
    }

    @ParameterizedTest
    @MethodSource("advertisementImages")
    void advertisementPage_previewImageFollowsTheLeadMedia(String mediaUrl, String contentType, Instant updatedAt, String expectedImage) {
        AdvertisementInfoDto ad = AdvertisementInfoDto.builder().id(5L).title("Bike").description("<p>Fast</p>")
                .mediaUrl(mediaUrl).mediaContentType(contentType).updatedAt(updatedAt).build();
        when(advertisementReadService.findById(5L)).thenReturn(Optional.of(ad));
        when(enrichmentService.enrichWithMedia(ad)).thenReturn(ad);

        Document document = render("/ads/5");

        assertThat(metaContents(document, "og:image")).isEqualTo(expectedImage == null ? List.of() : List.of(expectedImage));
        assertThat(jsonLd(document).contains("\"image\"")).isEqualTo(expectedImage != null);
    }

    static Stream<String> injectedTexts() {
        return Stream.of(
                "</script><img src=x onerror=alert(1)>",
                "</SCRIPT ><script>alert(1)</script>",
                "<!-- <script>",
                "a < b && c > d");
    }

    @ParameterizedTest
    @MethodSource("injectedTexts")
    void advertisementPage_titleWithMarkup_staysInsideTheJsonLdScript(String title) throws Exception {
        AdvertisementInfoDto ad = AdvertisementInfoDto.builder().id(5L).title(title).description("<p>Fast</p>").build();
        when(advertisementReadService.findById(5L)).thenReturn(Optional.of(ad));
        when(enrichmentService.enrichWithMedia(ad)).thenReturn(ad);

        Document served = Jsoup.parse(render("/ads/5").head().outerHtml());

        assertThat(served.head().select("script")).hasSize(1);
        assertThat(served.head().select("img")).isEmpty();
        assertThat(JsonMapper.builder().build().readTree(served.head().selectFirst("script").data()).get("name").asString()).isEqualTo(title);
    }

    @ParameterizedTest
    @MethodSource("injectedTexts")
    void providerPage_actorNameWithMarkup_staysInsideTheJsonLdScript(String name) throws Exception {
        ProviderProfileDto bare = ProviderProfileDto.builder().id(7L).actorId(100L).kind(ProviderKind.SHOP).about("<p>About</p>").build();
        when(providerProfileReadService.findById(7L)).thenReturn(Optional.of(bare));
        when(providerProfileEnrichmentService.enrichWithActor(bare)).thenReturn(bare.toBuilder().actorName(name).build());

        Document served = Jsoup.parse(render("/providers/7").head().outerHtml());

        assertThat(served.head().select("script")).hasSize(1);
        assertThat(served.head().select("img")).isEmpty();
        assertThat(JsonMapper.builder().build().readTree(served.head().selectFirst("script").data()).get("name").asString()).isEqualTo(name);
    }

    private Document render(String path) {
        Document document = Jsoup.parse("<html><head></head><body></body></html>");
        when(request.getPathInfo()).thenReturn(path);
        when(response.getDocument()).thenReturn(document);
        listener.modifyIndexHtmlResponse(response);
        return document;
    }

    private static List<String> metaContents(Document document, String property) {
        return document.head().select("meta[property=" + property + "]").eachAttr("content");
    }

    private static String jsonLd(Document document) {
        return document.head().selectFirst("script[type=application/ld+json]").data();
    }
}
