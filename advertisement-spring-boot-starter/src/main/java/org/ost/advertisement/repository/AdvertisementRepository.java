package org.ost.advertisement.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.advertisement.entity.Advertisement;
import org.ost.platform.advertisement.dto.AdvertisementFilterDto;
import org.ost.platform.advertisement.dto.AdvertisementInfoDto;
import org.ost.platform.advertisement.dto.DeletedAdvertisementDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.query.filter.SqlBoundFilter;
import org.ost.query.filter.SqlFilterBuilder;
import org.ost.query.sort.OrderByBuilder;
import org.ost.query.sort.PaginationSqlBuilder;
import org.ost.query.sort.SortField;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.ost.platform.advertisement.dto.AdvertisementFilterDto.Fields.*;
import static org.ost.query.filter.SqlCondition.*;

/** Bespoke {@code JdbcClient} queries for {@code advertisement} (filtering/sorting/pagination); trivial CRUD delegates to {@link AdvertisementCrudRepository}. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class AdvertisementRepository {

    private static final RowMapper<AdvertisementInfoDto> ROW_MAPPER = (rs, _) -> {
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        return AdvertisementInfoDto.builder()
                .id(rs.getObject("id", Long.class))
                .title(rs.getString("title"))
                .description(rs.getString("description"))
                .adKind(AdKind.valueOf(rs.getString("ad_kind")))
                .createdAt(createdAt != null ? createdAt.toInstant() : null)
                .updatedAt(updatedAt != null ? updatedAt.toInstant() : null)
                .createdBy(rs.getObject("created_by", Long.class))
                .version(rs.getObject("version", Long.class))
                .build();
    };

    private static final SqlFilterBuilder<AdvertisementFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
            SqlBoundFilter.of(title,          "a.title",        (m, v) -> like(m, v.getTitle())),
            SqlBoundFilter.of(createdAtStart, "a.created_at",   (m, v) -> after(m, v.getCreatedAtStart())),
            SqlBoundFilter.of(createdAtEnd,   "a.created_at",   (m, v) -> before(m, v.getCreatedAtEnd())),
            SqlBoundFilter.of(updatedAtStart, "a.updated_at",   (m, v) -> after(m, v.getUpdatedAtStart())),
            SqlBoundFilter.of(updatedAtEnd,   "a.updated_at",   (m, v) -> before(m, v.getUpdatedAtEnd())),
            SqlBoundFilter.of(adKinds,        "a.ad_kind",      (m, v) -> inSet(m, v.getAdKinds()))
    ));

    public static final SqlColumn ID = new SqlColumn("a", "id");

    private static final String ADVERTISEMENT_SELECT =
            "SELECT a.id, a.title, a.description, a.ad_kind, a.created_at, a.updated_at, a.created_by, a.version FROM advertisement a";

    private final JdbcClient jdbcClient;
    private final AdvertisementCrudRepository crud;

    public Advertisement save(@NonNull Advertisement ad) {
        try {
            return crud.save(ad);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleWriteException("Advertisement " + ad.getId() + " was modified by another session", e);
        }
    }
    public Optional<Advertisement> findById(@NonNull Long id) { return crud.findById(id); }

    public Optional<AdvertisementInfoDto> findAdvertisementById(@NonNull Long id) {
        return jdbcClient.sql(ADVERTISEMENT_SELECT + " WHERE a.id = :id AND a.deleted_at IS NULL")
                .paramSource(new MapSqlParameterSource("id", id))
                .query(ROW_MAPPER).optional();
    }

    public List<AdvertisementInfoDto> findByCreator(@NonNull Long userId) {
        return jdbcClient.sql(ADVERTISEMENT_SELECT + " WHERE a.created_by = :userId AND a.deleted_at IS NULL")
                .paramSource(new MapSqlParameterSource("userId", userId))
                .query(ROW_MAPPER).list();
    }

    private static final List<SortField> SORT_FIELDS = List.of(
            SortField.of(AdvertisementInfoDto.Fields.id,          "a.id"),
            SortField.of(AdvertisementInfoDto.Fields.title,       "a.title",
                    SortField.of(AdvertisementInfoDto.Fields.id, "a.id")),
            SortField.of(AdvertisementInfoDto.Fields.description, "a.description",
                    SortField.of(AdvertisementInfoDto.Fields.id, "a.id")),
            SortField.of(AdvertisementInfoDto.Fields.createdAt,   "a.created_at",
                    SortField.of(AdvertisementInfoDto.Fields.id, "a.id")),
            SortField.of(AdvertisementInfoDto.Fields.updatedAt,   "a.updated_at",
                    SortField.of(AdvertisementInfoDto.Fields.id, "a.id")));

    public List<AdvertisementInfoDto> findByFilter(@NonNull AdvertisementFilterDto filter, @NonNull Pageable pageable,
                                                    SqlPredicate taxonPredicate) {
        var params = new MapSqlParameterSource();
        String orderBy = OrderByBuilder.build(pageable.getSort(), SORT_FIELDS);
        String sql = (ADVERTISEMENT_SELECT + " WHERE a.deleted_at IS NULL%s%s%s%s")
                .formatted(buildTaxonClause(params, taxonPredicate), FILTER.build(params, filter, " AND "), orderBy, PaginationSqlBuilder.pageLimit(params, pageable));
        return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).list();
    }

    public Long countByFilter(@NonNull AdvertisementFilterDto filter, SqlPredicate taxonPredicate) {
        var params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM advertisement a WHERE a.deleted_at IS NULL%s%s"
                .formatted(buildTaxonClause(params, taxonPredicate), FILTER.build(params, filter, " AND "));
        return jdbcClient.sql(sql).paramSource(params).query(Long.class).single();
    }

    private static String buildTaxonClause(MapSqlParameterSource params, SqlPredicate predicate) {
        if (predicate == null) return "";
        params.addValues(predicate.params());
        return predicate.asAndClause();
    }

    public void softDelete(@NonNull Long id, @NonNull Long deletedByUserId, Long version) {
        int updated = jdbcClient.sql("""
                        UPDATE advertisement SET deleted_at = NOW(), deleted_by = :deletedBy, version = version + 1
                        WHERE id = :id AND version = :version AND deleted_at IS NULL
                        """)
                  .paramSource(new MapSqlParameterSource()
                          .addValue("id",        id)
                          .addValue("deletedBy", deletedByUserId)
                          .addValue("version",   version))
                  .update();
        if (updated == 0) {
            throw new StaleWriteException("Advertisement " + id + " was modified by another session");
        }
    }

    public Optional<DeletedAdvertisementDto> restore(@NonNull Long id) {
        return jdbcClient.sql("""
                        WITH old AS (SELECT id, created_by, deleted_at FROM advertisement
                                     WHERE id = :id AND deleted_at IS NOT NULL FOR UPDATE)
                        UPDATE advertisement a SET deleted_at = NULL, deleted_by = NULL, version = a.version + 1
                        FROM old WHERE a.id = old.id
                        RETURNING old.created_by, old.deleted_at
                        """)
                .paramSource(new MapSqlParameterSource("id", id))
                .query((rs, _) -> new DeletedAdvertisementDto(
                        rs.getObject("created_by", Long.class),
                        rs.getObject("deleted_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    public int deleteOlderThan(int days) {
        return jdbcClient.sql("DELETE FROM advertisement WHERE deleted_at < NOW() - MAKE_INTERVAL(days => :days)")
                  .paramSource(new MapSqlParameterSource("days", days)).update();
    }

    public List<Long> findExistingIds(@NonNull Long[] ids) {
        return jdbcClient.sql("SELECT id FROM advertisement WHERE id = ANY(:ids) AND deleted_at IS NULL")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(Long.class)
                .list();
    }

    public Set<Long> findOwnerIds(@NonNull Set<Long> userIds) {
        return Set.copyOf(jdbcClient.sql("SELECT DISTINCT created_by FROM advertisement WHERE created_by = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", userIds.toArray(new Long[0])))
                .query(Long.class)
                .list());
    }

    public void clearActorReferences(@NonNull Set<Long> userIds) {
        MapSqlParameterSource params = new MapSqlParameterSource("ids", userIds.toArray(new Long[0]));
        jdbcClient.sql("UPDATE advertisement SET updated_by = NULL WHERE updated_by = ANY(:ids)").paramSource(params).update();
        jdbcClient.sql("UPDATE advertisement SET deleted_by = NULL WHERE deleted_by = ANY(:ids)").paramSource(params).update();
    }

    /** Writes created_via with its own statement, so an ordinary save never changes it. */
    public void updateCreationChannel(@NonNull Long id, @NonNull CreationChannel channel) {
        int updated = jdbcClient.sql("UPDATE advertisement SET created_via = :channel WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("channel", channel.name()))
                .update();
        if (updated == 0) {
            throw new IllegalStateException("No advertisement row for id=" + id);
        }
    }

    public Optional<CreationChannel> findCreationChannel(@NonNull Long id) {
        return jdbcClient.sql("SELECT created_via FROM advertisement WHERE id = :id AND deleted_at IS NULL")
                .paramSource(new MapSqlParameterSource("id", id))
                .query(String.class).optional()
                .map(CreationChannel::valueOf);
    }

}
