package org.ost.integrationtests.level1.attachment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.attachment.config.AttachmentAutoConfiguration;
import org.ost.attachment.entities.Attachment;
import org.ost.attachment.repository.AttachmentRepository;
import org.ost.attachment.services.StorageService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestAutoConfig;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.core.spi.CurrentActorHook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import software.amazon.awssdk.services.s3.S3Client;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers {@code AttachmentRepository} dynamic SQL: soft-delete visibility, restore flow, retention cleanup selection and the loadMediaStats window query. */
@SpringBootTest(classes = {
        AttachmentAutoConfiguration.class,
        AttachmentRepositoryTest.TestConfig.class
})
class AttachmentRepositoryTest extends AbstractPostgresIntegrationTest {

    /** Context with empty auditor and current-actor beans, so no signed-in user is present; own config because RepositoryTestSupport's attachmentPortFactory clashes with AttachmentAutoConfiguration's. */
    @TestConfiguration
    @RepositoryTestAutoConfig
    @EnableJdbcAuditing
    static class TestConfig {

        @Bean
        AuditorAware<Long> auditorAware() {
            return Optional::empty;
        }

        @Bean
        CurrentActorHook currentActorHook() {
            return Optional::empty;
        }
    }

    @MockitoBean
    private S3Client s3Client;

    @MockitoBean
    private StorageService storageService;

    @Autowired
    private AttachmentRepository attachmentRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Attachment save(Long entityId, String url) {
        return attachmentRepository.save(Attachment.builder()
                .entityType(EntityType.ADVERTISEMENT)
                .entityId(entityId)
                .url(url)
                .filename(url)
                .contentType("image/jpeg")
                .size(100L)
                .build());
    }

    // raw insert to force a tied created_at, same technique as AuditLogRepositoryTest
    private Long insertTiedRow(Long entityId, String url, Instant createdAt) {
        return jdbcClient.sql("""
                        INSERT INTO attachment (entity_type, entity_id, url, filename, content_type, size, created_at)
                        VALUES (:entityType, :entityId, :url, :url, 'image/jpeg', 100, :createdAt)
                        RETURNING id
                        """)
                .paramSource(new MapSqlParameterSource()
                        .addValue("entityType", EntityType.ADVERTISEMENT.name())
                        .addValue("entityId", entityId)
                        .addValue("url", url)
                        .addValue("createdAt", OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC)))
                .query(Long.class)
                .single();
    }

    @Test
    void save_and_getByEntityId_excludesSoftDeletedRows() {
        Attachment active = save(1L, "active.jpg");
        Attachment deleted = save(1L, "deleted.jpg");
        attachmentRepository.softDelete(deleted.getId(), 42L);

        List<Attachment> result = attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L);

        assertThat(result).extracting(Attachment::getId).containsExactly(active.getId());
    }

    @Test
    void softDeleteAll_softDeletesEveryActiveAttachmentForTheEntity() {
        save(1L, "a.jpg");
        save(1L, "b.jpg");
        save(2L, "c.jpg");

        attachmentRepository.softDeleteAll(EntityType.ADVERTISEMENT, 1L, 42L);

        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L)).isEmpty();
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 2L)).hasSize(1);
    }

    @Test
    void restoreUndeleteThenRestoreMarkDeleted_targetSetBecomesActiveRestBecomesDeleted() {
        Attachment keep = save(1L, "keep.jpg");
        save(1L, "drop.jpg");
        attachmentRepository.softDeleteAll(EntityType.ADVERTISEMENT, 1L, 42L);

        // restoring to a snapshot where only "keep.jpg" should end up active
        attachmentRepository.restoreUndelete(EntityType.ADVERTISEMENT, 1L, new String[] {"keep.jpg"});
        attachmentRepository.restoreMarkDeleted(EntityType.ADVERTISEMENT, 1L, 42L, new String[] {"keep.jpg"});

        List<Attachment> active = attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L);
        assertThat(active).extracting(Attachment::getId).containsExactly(keep.getId());
    }

    private void backdateDeletedAt(Long attachmentId, int daysAgo) {
        jdbcClient.sql("UPDATE attachment SET deleted_at = :deletedAt WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("deletedAt", OffsetDateTime.ofInstant(
                                Instant.now().minus(daysAgo, ChronoUnit.DAYS), ZoneOffset.UTC))
                        .addValue("id", attachmentId))
                .update();
    }

    @Test
    void findUrlsDeletedOlderThan_excludesRecentlyDeletedButIncludesOldVideoRows() {
        Attachment oldDeleted = save(1L, "old.jpg");
        Attachment recentDeleted = save(1L, "recent.jpg");
        Attachment oldVideo = attachmentRepository.save(Attachment.builder()
                .entityType(EntityType.ADVERTISEMENT).entityId(1L)
                .url("https://youtube.com/watch?v=abc").filename("abc")
                .contentType("video/youtube").size(0L).build());
        attachmentRepository.softDelete(oldDeleted.getId(), 42L);
        attachmentRepository.softDelete(recentDeleted.getId(), 42L);
        attachmentRepository.softDelete(oldVideo.getId(), 42L);
        // backdate the "old" rows' deleted_at so they're actually past the retention window
        backdateDeletedAt(oldDeleted.getId(), 100);
        backdateDeletedAt(oldVideo.getId(), 100);

        List<AttachmentRepository.DeletableAttachment> candidates = attachmentRepository.findUrlsDeletedOlderThan(90);

        assertThat(candidates).extracting(AttachmentRepository.DeletableAttachment::url)
                .containsExactlyInAnyOrder("old.jpg", "https://youtube.com/watch?v=abc");
    }

    @Test
    void deleteByIds_removesOnlyTheGivenOldRows() {
        save(1L, "keep-active.jpg");
        Attachment toRemove = save(1L, "remove.jpg");
        attachmentRepository.softDelete(toRemove.getId(), 42L);
        backdateDeletedAt(toRemove.getId(), 100);

        List<String> deleted = attachmentRepository.deleteByIds(List.of(toRemove.getId()), 90);

        assertThat(deleted).containsExactly("remove.jpg");
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L))
                .extracting(Attachment::getUrl).containsExactly("keep-active.jpg");
    }

    @Test
    void deleteByIds_rowNoLongerSoftDeleted_survivesEvenIfIdIsInTheRequestedList() {
        Attachment restored = save(1L, "restored.jpg");
        attachmentRepository.softDelete(restored.getId(), 42L);
        backdateDeletedAt(restored.getId(), 100);
        // simulate a concurrent restore that ran between candidate-collection and this call
        attachmentRepository.restoreUndelete(EntityType.ADVERTISEMENT, 1L, new String[] {"restored.jpg"});

        List<String> deleted = attachmentRepository.deleteByIds(List.of(restored.getId()), 90);

        assertThat(deleted).isEmpty();
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L))
                .extracting(Attachment::getUrl).containsExactly("restored.jpg");
    }

    @Test
    void deleteByIds_sameUrlOnTwoEntities_removesOnlyTheOlderRow() {
        Attachment oldRow = save(1L, "shared.mp4");
        Attachment youngRow = save(2L, "shared.mp4");
        attachmentRepository.softDelete(oldRow.getId(), 42L);
        attachmentRepository.softDelete(youngRow.getId(), 42L);
        backdateDeletedAt(oldRow.getId(), 100);
        backdateDeletedAt(youngRow.getId(), 1);

        List<Long> candidateIds = attachmentRepository.findUrlsDeletedOlderThan(90).stream()
                .map(AttachmentRepository.DeletableAttachment::id).toList();
        List<String> deleted = attachmentRepository.deleteByIds(candidateIds, 90);

        assertThat(candidateIds).containsExactly(oldRow.getId());
        assertThat(deleted).containsExactly("shared.mp4");
        assertThat(jdbcClient.sql("SELECT id FROM attachment WHERE url = 'shared.mp4'")
                .query(Long.class).list())
                .containsExactly(youngRow.getId());
    }

    @Test
    void loadMediaStats_singleEntity_returnsEarliestActiveAttachmentAndCount() {
        save(1L, "first.jpg");
        save(1L, "second.jpg");

        AttachmentRepository.MediaStats stats = attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, 1L);

        assertThat(stats.mainUrl()).isEqualTo("first.jpg");
        assertThat(stats.count()).isEqualTo(2);
    }

    @Test
    void loadMediaStats_singleEntity_noAttachments_returnsEmptyStats() {
        AttachmentRepository.MediaStats stats = attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, 99L);

        assertThat(stats.mainUrl()).isNull();
        assertThat(stats.count()).isZero();
    }

    @Test
    void loadMediaStats_bulk_returnsPerEntityEarliestAttachmentAndCount() {
        save(1L, "ad1-first.jpg");
        save(1L, "ad1-second.jpg");
        save(2L, "ad2-only.jpg");

        Map<Long, AttachmentRepository.MediaStats> stats =
                attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, Set.of(1L, 2L, 3L));

        assertThat(stats.get(1L).mainUrl()).isEqualTo("ad1-first.jpg");
        assertThat(stats.get(1L).count()).isEqualTo(2);
        assertThat(stats.get(2L).mainUrl()).isEqualTo("ad2-only.jpg");
        assertThat(stats.get(2L).count()).isEqualTo(1);
        assertThat(stats).doesNotContainKey(3L);
    }

    @Test
    void loadMediaStats_singleEntity_tiedCreatedAt_pickIsDeterministicByLowestId() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        Long firstId = insertTiedRow(10L, "first.jpg", tiedInstant);
        insertTiedRow(10L, "second.jpg", tiedInstant);

        AttachmentRepository.MediaStats stats = attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, 10L);

        assertThat(stats.mainUrl()).isEqualTo("first.jpg");
        assertThat(firstId).isNotNull();
    }

    @Test
    void loadMediaStats_bulkAndSingle_tiedCreatedAt_agreeOnMainAttachment() {
        Instant tiedInstant = Instant.parse("2026-01-01T00:00:00Z");
        insertTiedRow(11L, "first.jpg", tiedInstant);
        insertTiedRow(11L, "second.jpg", tiedInstant);

        AttachmentRepository.MediaStats singleStats = attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, 11L);
        Map<Long, AttachmentRepository.MediaStats> bulkStats =
                attachmentRepository.loadMediaStats(EntityType.ADVERTISEMENT, Set.of(11L));

        assertThat(bulkStats.get(11L).mainUrl()).isEqualTo(singleStats.mainUrl());
    }

    @Test
    void getByEntityIdAndGetActiveUrls_orderByCreatedAtThenId_notByInsertOrder() {
        insertTiedRow(20L, "inserted-first.jpg", Instant.parse("2026-01-03T00:00:00Z"));
        insertTiedRow(20L, "inserted-second.jpg", Instant.parse("2026-01-02T00:00:00Z"));
        insertTiedRow(20L, "inserted-third.jpg", Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 20L))
                .extracting(Attachment::getUrl)
                .containsExactly("inserted-third.jpg", "inserted-second.jpg", "inserted-first.jpg");
        assertThat(attachmentRepository.getActiveUrls(EntityType.ADVERTISEMENT, 20L))
                .containsExactly("inserted-third.jpg", "inserted-second.jpg", "inserted-first.jpg");
    }

    @Test
    void getByEntityIdAndGetActiveUrls_tiedCreatedAt_brokenByLowerId() {
        Instant tiedInstant = Instant.parse("2026-01-02T00:00:00Z");
        insertTiedRow(21L, "tied-first.jpg", tiedInstant);
        insertTiedRow(21L, "tied-second.jpg", tiedInstant);
        insertTiedRow(21L, "older.jpg", Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 21L))
                .extracting(Attachment::getUrl)
                .containsExactly("older.jpg", "tied-first.jpg", "tied-second.jpg");
        assertThat(attachmentRepository.getActiveUrls(EntityType.ADVERTISEMENT, 21L))
                .containsExactly("older.jpg", "tied-first.jpg", "tied-second.jpg");
    }

    @Test
    void restoreDeletedAt_restoresOnlyTheAttachmentsDeletedAtThatMoment() {
        Instant moment = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Attachment first = save(1L, "first.jpg");
        Attachment second = save(1L, "second.jpg");
        Attachment later = save(1L, "later.jpg");
        Attachment otherEntity = save(2L, "other.jpg");
        setDeletedAt(first.getId(), moment);
        setDeletedAt(second.getId(), moment);
        setDeletedAt(later.getId(), moment.plusSeconds(60));
        setDeletedAt(otherEntity.getId(), moment);

        attachmentRepository.restoreDeletedAt(EntityType.ADVERTISEMENT, 1L, moment);

        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 1L))
                .extracting(Attachment::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
        assertThat(attachmentRepository.getByEntityId(EntityType.ADVERTISEMENT, 2L)).isEmpty();
    }

    private void setDeletedAt(Long attachmentId, Instant deletedAt) {
        jdbcClient.sql("UPDATE attachment SET deleted_at = :deletedAt WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("deletedAt", OffsetDateTime.ofInstant(deletedAt, ZoneOffset.UTC))
                        .addValue("id", attachmentId))
                .update();
    }
}
