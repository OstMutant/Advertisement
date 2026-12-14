package org.ost.integrationtests.level1.audit;

import lombok.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.audit.config.AuditAutoConfiguration;
import org.ost.audit.repository.AuditLogProjection;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestAutoConfig;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditSnapshotContentDto;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.audit.spi.AuditDomainHook;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.spi.CurrentActorHook;
import org.ost.platform.user.dto.UserSnapshotDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Sort;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the audit timeline version numbering breaks created_at ties by id, using directly inserted rows with identical timestamps. */
@SpringBootTest(classes = {
        AuditAutoConfiguration.class,
        AuditLogRepositoryTest.TestConfig.class
})
class AuditLogRepositoryTest extends AbstractPostgresIntegrationTest {

    /** Context with the audit domain hook and current-actor hook; own config because RepositoryTestSupport's auditPortFactory clashes with AuditAutoConfiguration's. */
    @TestConfiguration
    @RepositoryTestAutoConfig
    @EnableJdbcAuditing
    static class TestConfig {

        @Bean
        CurrentActorHook currentActorHook() {
            return Optional::empty;
        }

        @Bean
        AuditDomainHook auditDomainHook() {
            return new AuditDomainHook() {
                @Override
                public Map<Long, String> resolveNames(@NonNull Set<Long> actorIds) {
                    return Map.of();
                }

                @Override
                public Set<Long> findExisting(@NonNull EntityType entityType, @NonNull Set<Long> entityIds) {
                    return Set.of();
                }

                @Override
                public <T extends AuditableSnapshot> Optional<AuditSnapshotContentDto<T>> castIfKnown(
                        @NonNull AuditSnapshotContentDto<? extends AuditableSnapshot> content, @NonNull Class<T> targetClass) {
                    try {
                        return Optional.of(new AuditSnapshotContentDto<>(targetClass.cast(content.snapshotData()), content.version()));
                    } catch (ClassCastException _) {
                        return Optional.empty();
                    }
                }
            };
        }
    }

    @Autowired
    private org.ost.audit.repository.AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Long insertRow(EntityType entityType, Long entityId, Instant createdAt) {
        return insertRow(entityType, entityId, createdAt, 1L);
    }

    // inserts an explicit created_at, which save() cannot set because its column defaults to NOW()
    private Long insertRow(EntityType entityType, Long entityId, Instant createdAt, Long actorId) {
        return jdbcClient.sql("""
                        INSERT INTO audit_log (entity_type, entity_id, action_type, actor_id, created_at)
                        VALUES (:entityType, :entityId, 'CREATED', :actorId, :createdAt)
                        RETURNING id
                        """)
                .paramSource(new MapSqlParameterSource()
                        .addValue("entityType", entityType.name())
                        .addValue("entityId", entityId)
                        .addValue("actorId", actorId)
                        .addValue("createdAt", java.time.OffsetDateTime.ofInstant(createdAt, java.time.ZoneOffset.UTC),
                                java.sql.Types.TIMESTAMP_WITH_TIMEZONE))
                .query(Long.class)
                .single();
    }

    private Long insertRowWithSnapshot(EntityType entityType, Long entityId, Instant createdAt, String userName) {
        String snapshotJson = """
                {"@type":"user","name":"%s","email":"%s@example.com","role":"USER"}
                """.formatted(userName, userName).strip();
        return jdbcClient.sql("""
                        INSERT INTO audit_log (entity_type, entity_id, action_type, actor_id, created_at, snapshot_data)
                        VALUES (:entityType, :entityId, 'CREATED', 1, :createdAt, :snapshotData::jsonb)
                        RETURNING id
                        """)
                .paramSource(new MapSqlParameterSource()
                        .addValue("entityType", entityType.name())
                        .addValue("entityId", entityId)
                        .addValue("createdAt", java.time.OffsetDateTime.ofInstant(createdAt, java.time.ZoneOffset.UTC),
                                java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                        .addValue("snapshotData", snapshotJson))
                .query(Long.class)
                .single();
    }

    @Test
    void findTimeline_twoRowsSameCreatedAt_getDistinctVersions() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        Long firstId = insertRow(EntityType.USER, 1L, tiedInstant);
        Long secondId = insertRow(EntityType.USER, 1L, tiedInstant);

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.empty(), Sort.by("createdAt").ascending(), 0, 10);

        Map<Long, Integer> versionById = rows.stream()
                .collect(java.util.stream.Collectors.toMap(AuditLogProjection::id, AuditLogProjection::version));
        assertThat(versionById.get(firstId)).isNotEqualTo(versionById.get(secondId));
        assertThat(versionById.get(firstId)).isEqualTo(1);
        assertThat(versionById.get(secondId)).isEqualTo(2);
    }

    @Test
    void getSnapshotContent_twoRowsSameCreatedAt_getDistinctVersions() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        Long firstId = insertRow(EntityType.USER, 2L, tiedInstant);
        Long secondId = insertRow(EntityType.USER, 2L, tiedInstant);

        int firstVersion = auditLogRepository.getSnapshotContent(EntityType.USER, 2L, firstId).orElseThrow().version();
        int secondVersion = auditLogRepository.getSnapshotContent(EntityType.USER, 2L, secondId).orElseThrow().version();

        assertThat(firstVersion).isNotEqualTo(secondVersion);
        assertThat(firstVersion).isEqualTo(1);
        assertThat(secondVersion).isEqualTo(2);
    }

    @Test
    void getSnapshotContent_anotherEntityOrAnotherTypeOrMissingId_returnsEmpty() {
        Long id = insertRow(EntityType.USER, 2L, Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(auditLogRepository.getSnapshotContent(EntityType.USER, 2L, id)).isPresent();
        assertThat(auditLogRepository.getSnapshotContent(EntityType.USER, 3L, id)).isEmpty();
        assertThat(auditLogRepository.getSnapshotContent(EntityType.ADVERTISEMENT, 2L, id)).isEmpty();
        assertThat(auditLogRepository.getSnapshotContent(EntityType.USER, 2L, id + 1000)).isEmpty();
    }

    @Test
    void findTimeline_twoRowsSameCreatedAt_prevIdPointsAtTrueTiedPredecessor() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        Long firstId = insertRow(EntityType.USER, 4L, tiedInstant);
        Long secondId = insertRow(EntityType.USER, 4L, tiedInstant);

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.empty(), Sort.by("createdAt").ascending(), 0, 10);

        AuditLogProjection firstRow = rows.stream().filter(r -> r.id().equals(firstId)).findFirst().orElseThrow();
        AuditLogProjection secondRow = rows.stream().filter(r -> r.id().equals(secondId)).findFirst().orElseThrow();
        assertThat(firstRow.prevId()).isNull();
        assertThat(secondRow.prevId()).isEqualTo(firstId);
    }

    @Test
    void findTimeline_twoRowsSameCreatedAt_prevSnapshotMatchesTiedPredecessor() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        insertRowWithSnapshot(EntityType.USER, 5L, tiedInstant, "first");
        Long secondId = insertRowWithSnapshot(EntityType.USER, 5L, tiedInstant, "second");

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.empty(), Sort.by("createdAt").ascending(), 0, 10);

        AuditLogProjection secondRow = rows.stream()
                .filter(r -> r.id().equals(secondId)).findFirst().orElseThrow();
        assertThat(secondRow.prevSnapshot()).isNotNull();
        assertThat(secondRow.prevSnapshot().displayName()).contains("first");
    }

    @Test
    void getLastSnapshot_twoRowsSameCreatedAt_returnsHighestId() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        insertRowWithSnapshot(EntityType.USER, 6L, tiedInstant, "first");
        insertRowWithSnapshot(EntityType.USER, 6L, tiedInstant, "second");

        AuditableSnapshot last = auditLogRepository.getLastSnapshot(EntityType.USER, 6L).orElseThrow();

        assertThat(last.displayName()).contains("second");
    }

    @Test
    void getLastSnapshotIds_returnsTheIdOfTheNewestEntryOfEachEntity_andOmitsEntitiesWithNone() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        insertRowWithSnapshot(EntityType.USER, 60L, t, "first");
        Long secondId = insertRowWithSnapshot(EntityType.USER, 60L, t.plusSeconds(1), "second");
        Long onlyId = insertRowWithSnapshot(EntityType.USER, 61L, t, "only");

        Map<Long, Long> lastIds = auditLogRepository.getLastSnapshotIds(EntityType.USER, Set.of(60L, 61L, 62L));

        assertThat(lastIds).containsExactlyInAnyOrderEntriesOf(Map.of(60L, secondId, 61L, onlyId));
    }

    @Test
    void getLastSnapshotIds_ignoresEntriesOfAnotherEntityType() {
        Long advertisementRowId = insertRowWithSnapshot(EntityType.ADVERTISEMENT, 63L, Instant.parse("2026-01-01T00:00:00Z"), "other");

        assertThat(auditLogRepository.getLastSnapshotIds(EntityType.USER, Set.of(63L))).isEmpty();
        assertThat(auditLogRepository.getLastSnapshotIds(EntityType.ADVERTISEMENT, Set.of(63L)))
                .containsExactlyEntriesOf(Map.of(63L, advertisementRowId));
    }

    // insertRowWithSnapshot() writes snapshot_data with no "schemaVersion" key -- must still deserialize.
    @Test
    void getLastSnapshot_legacySnapshotWithNoSchemaVersionKey_stillDeserializesCorrectly() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        insertRowWithSnapshot(EntityType.USER, 7L, t, "legacy");

        AuditableSnapshot snapshot = auditLogRepository.getLastSnapshot(EntityType.USER, 7L).orElseThrow();

        assertThat(snapshot).isInstanceOf(UserSnapshotDto.class);
        UserSnapshotDto userSnapshot = (UserSnapshotDto) snapshot;
        assertThat(userSnapshot.name()).isEqualTo("legacy");
        assertThat(userSnapshot.email()).isEqualTo("legacy@example.com");
        assertThat(userSnapshot.role()).isEqualTo("USER");
    }

    // A later insert can carry an earlier created_at, so version/prevId must follow id, not created_at.
    @Test
    void findTimeline_createdAtReversed_versionAndPrevIdFollowInsertionOrder() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        Long firstId = insertRow(EntityType.USER, 8L, t);
        Long secondId = insertRow(EntityType.USER, 8L, t.minusSeconds(1));

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.empty(), Sort.by("createdAt").ascending(), 0, 10);

        AuditLogProjection firstRow = rows.stream().filter(r -> r.id().equals(firstId)).findFirst().orElseThrow();
        AuditLogProjection secondRow = rows.stream().filter(r -> r.id().equals(secondId)).findFirst().orElseThrow();
        assertThat(firstRow.version()).isEqualTo(1);
        assertThat(firstRow.prevId()).isNull();
        assertThat(secondRow.version()).isEqualTo(2);
        assertThat(secondRow.prevId()).isEqualTo(firstId);
    }

    // The actorIds filter matches any selected actor (= ANY), not just one.
    @Test
    void findTimeline_actorIdsFilter_matchesAnyOfSelectedActors() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        Long rowActor10 = insertRow(EntityType.USER, 3L, t, 10L);
        Long rowActor20 = insertRow(EntityType.USER, 3L, t.plusSeconds(1), 20L);
        insertRow(EntityType.USER, 3L, t.plusSeconds(2), 30L);

        AuditTimelineFilterDto filter = AuditTimelineFilterDto.builder().actorIds(Set.of(10L, 20L)).build();

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(filter, Sort.by("createdAt").ascending(), 0, 10);
        assertThat(rows).extracting(AuditLogProjection::id).containsExactlyInAnyOrder(rowActor10, rowActor20);
        assertThat(auditLogRepository.countTimeline(filter)).isEqualTo(2);
    }

    @Test
    void countTimeline_emptyFilter_countsAllRows() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        insertRow(EntityType.USER, 3L, t, 10L);
        insertRow(EntityType.USER, 4L, t.plusSeconds(1), 20L);

        assertThat(auditLogRepository.countTimeline(AuditTimelineFilterDto.empty())).isEqualTo(2);
    }

    private Map<Long, AuditLogProjection> unfilteredById() {
        return auditLogRepository.findTimeline(AuditTimelineFilterDto.empty(), Sort.by("createdAt").ascending(), 0, 100).stream()
                .collect(java.util.stream.Collectors.toMap(AuditLogProjection::id, r -> r));
    }

    private void assertSameVersionAndPredecessorAsUnfiltered(List<AuditLogProjection> filteredRows) {
        Map<Long, AuditLogProjection> unfiltered = unfilteredById();
        for (AuditLogProjection row : filteredRows) {
            AuditLogProjection expected = unfiltered.get(row.id());
            assertThat(row.version()).isEqualTo(expected.version());
            assertThat(row.prevId()).isEqualTo(expected.prevId());
            assertThat(row.prevSnapshot()).isEqualTo(expected.prevSnapshot());
        }
    }

    @Test
    void findTimeline_actorFilter_keepsVersionAndPredecessorOfEachRow() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        Long first = insertRow(EntityType.USER, 30L, t, 10L);
        insertRow(EntityType.USER, 30L, t.plusSeconds(1), 20L);
        Long third = insertRow(EntityType.USER, 30L, t.plusSeconds(2), 10L);

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.builder().actorIds(Set.of(10L)).build(), Sort.by("createdAt").ascending(), 0, 10);

        assertThat(rows).extracting(AuditLogProjection::id).containsExactlyInAnyOrder(first, third);
        AuditLogProjection thirdRow = rows.stream().filter(r -> r.id().equals(third)).findFirst().orElseThrow();
        assertThat(thirdRow.version()).isEqualTo(3);
        assertThat(thirdRow.prevId()).isNotEqualTo(first);
        assertSameVersionAndPredecessorAsUnfiltered(rows);
    }

    @Test
    void findTimeline_dateRangeFilter_keepsVersionAndPredecessorOfEachRow() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        Long first = insertRow(EntityType.USER, 31L, t);
        Long second = insertRow(EntityType.USER, 31L, t.plusSeconds(60));
        insertRow(EntityType.USER, 31L, t.plusSeconds(120));

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.builder().fromDate(t.plusSeconds(30)).toDate(t.plusSeconds(90)).build(),
                Sort.by("createdAt").ascending(), 0, 10);

        assertThat(rows).extracting(AuditLogProjection::id).containsExactly(second);
        assertThat(rows.getFirst().version()).isEqualTo(2);
        assertThat(rows.getFirst().prevId()).isEqualTo(first);
        assertSameVersionAndPredecessorAsUnfiltered(rows);
    }

    @Test
    void findTimeline_entityTypeFilter_keepsVersionAndPredecessorOfEachRow() {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        insertRowWithSnapshot(EntityType.USER, 32L, t, "first");
        insertRowWithSnapshot(EntityType.ADVERTISEMENT, 32L, t.plusSeconds(1), "other");
        Long second = insertRowWithSnapshot(EntityType.USER, 32L, t.plusSeconds(2), "second");

        List<AuditLogProjection> rows = auditLogRepository.findTimeline(
                AuditTimelineFilterDto.builder().entityTypes(Set.of(EntityType.USER)).build(), Sort.by("createdAt").ascending(), 0, 10);

        assertThat(rows).hasSize(2);
        AuditLogProjection secondRow = rows.stream().filter(r -> r.id().equals(second)).findFirst().orElseThrow();
        assertThat(secondRow.version()).isEqualTo(2);
        assertThat(secondRow.prevSnapshot().displayName()).contains("first");
        assertSameVersionAndPredecessorAsUnfiltered(rows);
    }

    @Test
    void findTimeline_pages_togetherEqualTheFullOrderedResultWithTiesBrokenById() {
        Instant tied = Instant.parse("2026-01-01T00:00:00Z");
        insertRow(EntityType.USER, 40L, tied);
        insertRow(EntityType.USER, 40L, tied);
        insertRow(EntityType.USER, 41L, tied);
        insertRow(EntityType.USER, 41L, tied.plusSeconds(1));
        insertRow(EntityType.ADVERTISEMENT, 40L, tied.minusSeconds(1));

        Sort sort = Sort.by("createdAt").ascending();
        List<Long> full = auditLogRepository.findTimeline(AuditTimelineFilterDto.empty(), sort, 0, 10).stream()
                .map(AuditLogProjection::id).toList();
        List<Long> paged = new java.util.ArrayList<>();
        for (int page = 0; page < 3; page++) {
            auditLogRepository.findTimeline(AuditTimelineFilterDto.empty(), sort, page, 2)
                    .forEach(r -> paged.add(r.id()));
        }

        assertThat(full).hasSize(5);
        assertThat(paged).isEqualTo(full);
    }
}
