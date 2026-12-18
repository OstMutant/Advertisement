package org.ost.orchestrator.util;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class OgMetadataCacheTest {

    private static final Long ID = 1L;
    private static final Long OTHER_ID = 2L;

    @Test
    void find_secondRead_comesFromTheCache() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        AtomicInteger loads = new AtomicInteger();
        Function<Long, Optional<String>> loader = id -> {
            loads.incrementAndGet();
            return Optional.of("v" + id);
        };

        Optional<String> first = cache.find(ID, loader);
        Optional<String> second = cache.find(ID, loader);

        assertThat(second).isEqualTo(first);
        assertThat(loads).hasValue(1);
    }

    @Test
    void find_afterInvalidate_loadsAgain() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        AtomicInteger loads = new AtomicInteger();
        Function<Long, Optional<String>> loader = id -> {
            loads.incrementAndGet();
            return Optional.of("v" + id);
        };
        cache.find(ID, loader);

        cache.invalidate(ID);
        cache.find(ID, loader);

        assertThat(loads).hasValue(2);
    }

    @Test
    void find_absentEntry_isCachedOnTheSecondRead() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        AtomicInteger loads = new AtomicInteger();
        Function<Long, Optional<String>> loader = id -> {
            loads.incrementAndGet();
            return Optional.empty();
        };

        Optional<String> first = cache.find(ID, loader);
        Optional<String> second = cache.find(ID, loader);

        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
        assertThat(loads).hasValue(1);
    }

    @Test
    void find_afterInvalidate_absentEntryIsLoadedAgain() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        cache.find(ID, id -> Optional.empty());
        cache.invalidate(ID);

        Optional<String> result = cache.find(ID, id -> Optional.of("v" + id));

        assertThat(result).contains("v1");
    }

    @Test
    void invalidate_ofOneId_keepsTheOtherId() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        Map<Long, Integer> calls = new HashMap<>();
        Function<Long, Optional<String>> loader = id -> {
            calls.merge(id, 1, Integer::sum);
            return Optional.of("v" + id);
        };
        cache.find(ID, loader);
        cache.find(OTHER_ID, loader);

        cache.invalidate(ID);
        cache.find(ID, loader);
        cache.find(OTHER_ID, loader);

        assertThat(calls).containsEntry(ID, 2).containsEntry(OTHER_ID, 1);
    }

    @Test
    void invalidateAll_loadsEveryIdAgain() {
        OgMetadataCache<String> cache = new OgMetadataCache<>();
        Map<Long, Integer> calls = new HashMap<>();
        Function<Long, Optional<String>> loader = id -> {
            calls.merge(id, 1, Integer::sum);
            return Optional.of("v" + id);
        };
        cache.find(ID, loader);
        cache.find(OTHER_ID, loader);

        cache.invalidateAll();
        cache.find(ID, loader);
        cache.find(OTHER_ID, loader);

        assertThat(calls).containsEntry(ID, 2).containsEntry(OTHER_ID, 2);
    }
}
