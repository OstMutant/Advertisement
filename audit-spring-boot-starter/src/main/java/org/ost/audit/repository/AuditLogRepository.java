package org.ost.audit.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditSnapshotContentDto;
import org.ost.platform.audit.dto.AuditTimelineFilterDto;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityType;
import org.ost.query.filter.SqlBoundFilter;
import org.ost.query.filter.SqlFilterBuilder;
import org.ost.query.sort.OrderByBuilder;
import org.ost.query.sort.SortField;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.ost.platform.audit.dto.AuditTimelineFilterDto.Fields.actionTypes;
import static org.ost.platform.audit.dto.AuditTimelineFilterDto.Fields.actorIds;
import static org.ost.platform.audit.dto.AuditTimelineFilterDto.Fields.entityTypes;
import static org.ost.platform.audit.dto.AuditTimelineFilterDto.Fields.fromDate;
import static org.ost.platform.audit.dto.AuditTimelineFilterDto.Fields.toDate;
import static org.ost.query.filter.SqlCondition.after;
import static org.ost.query.filter.SqlCondition.anyOf;
import static org.ost.query.filter.SqlCondition.before;
import static org.ost.query.filter.SqlCondition.inSet;

/** Persistence layer for the audit subsystem: reads and writes of {@code audit_log}, with each row's version and previous snapshot computed at read time (window functions for one entity's history, lookups on the page's rows for the timeline). */
@Slf4j
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class AuditLogRepository {

    private static final List<SortField> SORT_FIELDS = List.of(
            SortField.of(AuditTimelineItemDto.Fields.createdAt, "al.created_at", Sort.Direction.DESC,
                    SortField.of(AuditTimelineItemDto.Fields.snapshotId, "al.id")));

    private static final SqlFilterBuilder<AuditTimelineFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
            SqlBoundFilter.of(actorIds,    "al.actor_id",    (m, v) -> anyOf(m, v.getActorIds())),
            SqlBoundFilter.of(entityTypes, "al.entity_type", (m, v) -> inSet(m, v.getEntityTypes())),
            SqlBoundFilter.of(actionTypes, "al.action_type", (m, v) -> inSet(m, v.getActionTypes())),
            SqlBoundFilter.of(fromDate,    "al.created_at",  (m, v) -> after(m, v.getFromDate())),
            SqlBoundFilter.of(toDate,      "al.created_at",  (m, v) -> before(m, v.getToDate()))
    ));

    @Qualifier("auditObjectMapper") private final ObjectMapper objectMapper;
    private final JdbcClient                                   jdbcClient;

    private final RowMapper<AuditLogProjection> projectionMapper = (rs, rowNum) -> new AuditLogProjection(
            rs.getObject("id", Long.class),
            EntityType.valueOf(rs.getString("entity_type")),
            rs.getObject("entity_id", Long.class),
            ActionType.valueOf(rs.getString("action_type")),
            parseSnapshot(rs.getString("snapshot_data")),
            rs.getObject("actor_id", Long.class),
            instant(rs, "created_at"),
            rs.getInt("version"),
            rs.getObject("prev_id", Long.class),
            parseSnapshot(rs.getString("prev_snapshot_data")));

    private final RowMapper<AuditSnapshotContentDto<? extends AuditableSnapshot>> snapshotContentMapper = (rs, rowNum) ->
            new AuditSnapshotContentDto<>(parseSnapshot(rs.getString("snapshot_data")), rs.getInt("version"));

    // ── Write ─────────────────────────────────────────────────────────────────

    public void save(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull ActionType actionType,
                     @NonNull AuditableSnapshot snapshotData, Long actorId) {
        jdbcClient.sql("""
                        INSERT INTO audit_log (entity_type, entity_id, action_type, snapshot_data, actor_id)
                        VALUES (:entityType, :entityId, :actionType, :snapshotData, :actorId)
                        """)
                  .paramSource(new MapSqlParameterSource()
                          .addValue("entityType",   entityType.name())
                          .addValue("entityId",     entityId)
                          .addValue("actionType",   actionType.name())
                          .addValue("snapshotData", toSnapshotJson(snapshotData), Types.OTHER)
                          .addValue("actorId",      actorId))
                  .update();
    }

    public int deleteOlderThan(int days) {
        return jdbcClient.sql("DELETE FROM audit_log WHERE created_at < NOW() - MAKE_INTERVAL(days => :days)")
                  .paramSource(new MapSqlParameterSource("days", days)).update();
    }

    // ── Read — generic rows ───────────────────────────────────────────────────

    public List<AuditLogProjection> findRows(@NonNull EntityType entityType, @NonNull Long entityId, Long filterActorId, int limit) {
        String sql = """
                    WITH numbered AS (
                        SELECT id, entity_type, entity_id, action_type, actor_id, created_at,
                               snapshot_data::text                                                       AS snapshot_data,
                               ROW_NUMBER() OVER (PARTITION BY entity_type, entity_id ORDER BY id)       AS version,
                               LAG(id)                  OVER (PARTITION BY entity_type, entity_id ORDER BY id) AS prev_id,
                               LAG(snapshot_data::text) OVER (PARTITION BY entity_type, entity_id ORDER BY id) AS prev_snapshot_data
                        FROM audit_log
                        WHERE entity_type = :entityType AND entity_id = :entityId
                    )
                    SELECT * FROM numbered
                    WHERE CAST(:filterActorId AS BIGINT) IS NULL OR actor_id = :filterActorId
                    ORDER BY id DESC
                    LIMIT :limit
                    """;
        return jdbcClient.sql(sql)
                         .paramSource(new MapSqlParameterSource()
                                 .addValue("entityType",    entityType.name())
                                 .addValue("entityId",      entityId)
                                 .addValue("filterActorId", filterActorId)
                                 .addValue("limit",         limit))
                         .query(projectionMapper)
                         .list();
    }

    public List<AuditLogProjection> findTimeline(@NonNull AuditTimelineFilterDto filter, @NonNull Sort sort, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit",  size)
                .addValue("offset", (long) page * size);
        String orderBy = OrderByBuilder.build(sort, SORT_FIELDS);
        String sql = """
                        WITH page AS (
                            SELECT al.* FROM audit_log al%s
                            %s
                            LIMIT :limit OFFSET :offset
                        )
                        SELECT al.id, al.entity_type, al.entity_id, al.action_type, al.actor_id, al.created_at,
                               al.snapshot_data::text AS snapshot_data,
                               (SELECT COUNT(*) FROM audit_log v
                                WHERE v.entity_type = al.entity_type AND v.entity_id = al.entity_id AND v.id <= al.id) AS version,
                               prev.id AS prev_id,
                               prev.snapshot_data::text AS prev_snapshot_data
                        FROM page al
                        LEFT JOIN LATERAL (
                            SELECT p.id, p.snapshot_data FROM audit_log p
                            WHERE p.entity_type = al.entity_type AND p.entity_id = al.entity_id AND p.id < al.id
                            ORDER BY p.id DESC LIMIT 1
                        ) prev ON TRUE
                        %s
                        """.formatted(FILTER.build(params, filter, " WHERE "), orderBy, orderBy);
        return jdbcClient.sql(sql).paramSource(params).query(projectionMapper).list();
    }

    public int countTimeline(@NonNull AuditTimelineFilterDto filter) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM audit_log al%s"
                .formatted(FILTER.build(params, filter, " WHERE "));
        return jdbcClient.sql(sql).paramSource(params).query(Integer.class).single();
    }

    // ── Read — snapshot-specific (used by DefaultAuditPort for the activity panel and the restore flows) ─

    public Optional<AuditableSnapshot> getLastSnapshot(@NonNull EntityType entityType, @NonNull Long entityId) {
        return jdbcClient.sql("""
                        SELECT snapshot_data::text FROM audit_log
                        WHERE entity_type = :entityType AND entity_id = :entityId
                        ORDER BY id DESC LIMIT 1
                        """)
                         .paramSource(new MapSqlParameterSource()
                                 .addValue("entityType", entityType.name())
                                 .addValue("entityId",   entityId))
                         .query(String.class)
                         .optional()
                         .map(this::parseSnapshot);
    }

    public Map<Long, Long> getLastSnapshotIds(@NonNull EntityType entityType, @NonNull Set<Long> entityIds) {
        return jdbcClient.sql("""
                        SELECT DISTINCT ON (entity_id) entity_id, id
                        FROM audit_log
                        WHERE entity_type = :entityType AND entity_id = ANY(:entityIds)
                        ORDER BY entity_id, id DESC
                        """)
                         .paramSource(new MapSqlParameterSource()
                                 .addValue("entityType", entityType.name())
                                 .addValue("entityIds", entityIds.toArray(new Long[0])))
                         .query((rs, rowNum) -> Map.entry(rs.getLong("entity_id"), rs.getLong("id")))
                         .list()
                         .stream()
                         .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public Optional<AuditSnapshotContentDto<? extends AuditableSnapshot>> getSnapshotContent(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull Long snapshotId) {
        return jdbcClient.sql("""
                        SELECT a.snapshot_data::text AS snapshot_data,
                               (SELECT COUNT(*) FROM audit_log b
                                WHERE b.entity_type = a.entity_type
                                  AND b.entity_id   = a.entity_id
                                  AND b.id <= a.id)::int AS version
                        FROM audit_log a
                        WHERE a.id = :id AND a.entity_type = :entityType AND a.entity_id = :entityId
                        """)
                         .paramSource(new MapSqlParameterSource().addValue("id", snapshotId).addValue("entityType", entityType.name())
                                                              .addValue("entityId", entityId))
                         .query(snapshotContentMapper)
                         .optional();
    }


    // ── Helpers ───────────────────────────────────────────────────────────────

    private String toSnapshotJson(AuditableSnapshot snapshot) {
        try {
            return objectMapper.writerFor(AuditableSnapshot.class).writeValueAsString(snapshot);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize snapshot: " + snapshot.getClass().getSimpleName(), e);
        }
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts != null ? ts.toInstant() : null;
    }

    private AuditableSnapshot parseSnapshot(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, AuditableSnapshot.class);
        } catch (Exception e) {
            log.warn("Failed to deserialize snapshot: {}", json.substring(0, Math.min(json.length(), 120)), e);
            return null;
        }
    }

}
