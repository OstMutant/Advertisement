package org.ost.orchestrator.cache;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link PublicContentCache} loads an entry once, present or absent, and again after it is invalidated. */
class PublicContentCacheTest {

    private static final Long ID = 1L;
    private static final Long OTHER_ID = 2L;

    private static PublicContentCache<Long, Optional<String>> cache() {
        return new PublicContentCache<>(Duration.ofMinutes(5), 500, (cache, ref) -> cache.invalidate(ref.entityId()));
    }

    @Test
    void find_secondRead_comesFromTheCache() {
        PublicContentCache<Long, Optional<String>> cache = cache();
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
        PublicContentCache<Long, Optional<String>> cache = cache();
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
        PublicContentCache<Long, Optional<String>> cache = cache();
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
        PublicContentCache<Long, Optional<String>> cache = cache();
        cache.find(ID, id -> Optional.empty());
        cache.invalidate(ID);

        Optional<String> result = cache.find(ID, id -> Optional.of("v" + id));

        assertThat(result).contains("v1");
    }

    @Test
    void invalidate_ofOneId_keepsTheOtherId() {
        PublicContentCache<Long, Optional<String>> cache = cache();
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
        PublicContentCache<Long, Optional<String>> cache = cache();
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

    @Test
    void changed_appliesTheRuleOfTheCache() {
        PublicContentCache<Long, Optional<String>> cache = cache();
        cache.find(ID, id -> Optional.of("old"));

        cache.changed(new EntityRef(EntityType.ADVERTISEMENT, ID));

        assertThat(cache.find(ID, id -> Optional.of("new"))).contains("new");
    }
}
