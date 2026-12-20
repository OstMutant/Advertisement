package org.ost.orchestrator.cache;

import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Optional;

/** Declares the caches of public content, each with its lifetime, size and the changes that empty it. */
@Configuration(proxyBeanMethods = false)
public class PublicContentCacheConfig {

    public static final String SITEMAP_KEY = "sitemap";

    private static final Duration PREVIEW_TTL      = Duration.ofMinutes(5);
    private static final long     PREVIEW_MAX_SIZE = 500;

    @Bean("advertisementOgCache")
    public PublicContentCache<Long, Optional<AdvertisementInfoDto>> advertisementOgCache() {
        return new PublicContentCache<>(PREVIEW_TTL, PREVIEW_MAX_SIZE, (cache, ref) -> {
            if (ref.entityType() == EntityType.ADVERTISEMENT) cache.invalidate(ref.entityId());
        });
    }

    @Bean("providerProfileOgCache")
    public PublicContentCache<Long, Optional<ProviderProfileDto>> providerProfileOgCache() {
        return new PublicContentCache<>(PREVIEW_TTL, PREVIEW_MAX_SIZE, (cache, ref) -> {
            if (ref.entityType() == EntityType.PROVIDER_PROFILE) cache.invalidate(ref.entityId());
            if (ref.entityType() == EntityType.USER) cache.invalidateAll();
        });
    }

    @Bean("sitemapCache")
    public PublicContentCache<String, String> sitemapCache() {
        return new PublicContentCache<>(Duration.ofMinutes(15), 1, (cache, ref) -> {
            if (ref.entityType() == EntityType.ADVERTISEMENT || ref.entityType() == EntityType.PROVIDER_PROFILE) cache.invalidate(SITEMAP_KEY);
        });
    }
}
