package org.ost.orchestrator.cache;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Which changes make each cache of {@link PublicContentCacheConfig} forget: both previews and the sitemap. */
class PublicContentCacheConfigTest {

    private static final Long ID = 1L;

    private final PublicContentCacheConfig configuration = new PublicContentCacheConfig();

    @ParameterizedTest
    @CsvSource({"ADVERTISEMENT, 1, true", "ADVERTISEMENT, 2, false", "PROVIDER_PROFILE, 1, false", "USER, 1, false"})
    void advertisementPreview_forgetsOnlyTheChangedAdvertisement(EntityType type, Long changedId, boolean forgotten) {
        assertThat(forgets(configuration.advertisementOgCache(), type, changedId)).isEqualTo(forgotten);
    }

    @ParameterizedTest
    @CsvSource({"PROVIDER_PROFILE, 1, true", "PROVIDER_PROFILE, 2, false", "USER, 2, true", "ADVERTISEMENT, 1, false"})
    void providerPreview_forgetsTheChangedProfileAndEverythingAfterAUserChange(EntityType type, Long changedId, boolean forgotten) {
        assertThat(forgets(configuration.providerProfileOgCache(), type, changedId)).isEqualTo(forgotten);
    }

    @ParameterizedTest
    @CsvSource({"ADVERTISEMENT, true", "PROVIDER_PROFILE, true", "USER, false", "TAXON, false"})
    void sitemap_forgetsAfterAChangeOfAListedEntry(EntityType type, boolean forgotten) {
        PublicContentCache<String, String> cache = configuration.sitemapCache();
        cache.find(PublicContentCacheConfig.SITEMAP_KEY, _ -> "old");

        cache.changed(new EntityRef(type, ID));

        assertThat(cache.find(PublicContentCacheConfig.SITEMAP_KEY, _ -> "new")).isEqualTo(forgotten ? "new" : "old");
    }

    private static <T> boolean forgets(PublicContentCache<Long, Optional<T>> cache, EntityType type, Long changedId) {
        cache.find(ID, _ -> Optional.empty());
        cache.changed(new EntityRef(type, changedId));
        boolean[] loaded = {false};
        cache.find(ID, _ -> {
            loaded[0] = true;
            return Optional.empty();
        });
        return loaded[0];
    }
}
