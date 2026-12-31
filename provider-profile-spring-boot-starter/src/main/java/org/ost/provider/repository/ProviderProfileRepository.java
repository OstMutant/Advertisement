package org.ost.provider.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileFilterDto;
import org.ost.platform.providerprofile.dto.ProviderProfileScope;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.provider.entity.ProviderProfile;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.ost.platform.providerprofile.dto.ProviderProfileFilterDto.Fields.*;
import static org.ost.query.filter.SqlCondition.*;

/** Bespoke {@code JdbcClient} queries for {@code provider_profile} (filtering/sorting/pagination); trivial CRUD delegates to {@link ProviderProfileCrudRepository}. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class ProviderProfileRepository {

    private static final RowMapper<ProviderProfileDto> ROW_MAPPER = (rs, _) -> {
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        return ProviderProfileDto.builder()
                .id(rs.getObject("id", Long.class))
                .actorId(rs.getObject("actor_id", Long.class))
                .kind(ProviderKind.valueOf(rs.getString("kind")))
                .about(rs.getString("about"))
                .createdAt(createdAt != null ? createdAt.toInstant() : null)
                .updatedAt(updatedAt != null ? updatedAt.toInstant() : null)
                .version(rs.getObject("version", Long.class))
                .build();
    };

    private static final SqlFilterBuilder<ProviderProfileFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
            SqlBoundFilter.of(kinds,          "pp.kind",          (m, v) -> inSet(m, v.getKinds())),
            SqlBoundFilter.of(createdAtStart, "pp.created_at",    (m, v) -> after(m, v.getCreatedAtStart())),
            SqlBoundFilter.of(createdAtEnd,   "pp.created_at",    (m, v) -> before(m, v.getCreatedAtEnd())),
            SqlBoundFilter.of(updatedAtStart, "pp.updated_at",    (m, v) -> after(m, v.getUpdatedAtStart())),
            SqlBoundFilter.of(updatedAtEnd,   "pp.updated_at",    (m, v) -> before(m, v.getUpdatedAtEnd()))
    ));

    private static final String SELECT = """
            SELECT pp.id, pp.actor_id, pp.kind, pp.about, pp.created_at, pp.updated_at, pp.version
            FROM provider_profile pp
            """;

    public static final SqlColumn ID = new SqlColumn("pp", "id");

    private final JdbcClient jdbcClient;
    private final ProviderProfileCrudRepository crud;

    public ProviderProfile save(@NonNull ProviderProfile profile) {
        try {
            return crud.save(profile);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleWriteException("ProviderProfile " + profile.getId() + " was modified by another session", e);
        }
    }
    public Optional<ProviderProfile> findById(@NonNull Long id)   { return crud.findById(id); }

    public Optional<ProviderProfileDto> findProviderProfileById(@NonNull Long id) {
        return jdbcClient.sql(SELECT + "WHERE pp.id = :id")
                .paramSource(new MapSqlParameterSource("id", id))
                .query(ROW_MAPPER).optional();
    }

    public Optional<ProviderProfileDto> findByActorId(@NonNull Long actorId) {
        return jdbcClient.sql(SELECT + "WHERE pp.actor_id = :actorId")
                .paramSource(new MapSqlParameterSource("actorId", actorId))
                .query(ROW_MAPPER).optional();
    }

    public List<ProviderProfileDto> findProviderProfilesByIds(@NonNull Long[] ids) {
        return jdbcClient.sql(SELECT + "WHERE pp.id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(ROW_MAPPER).list();
    }

    public List<ProviderProfileDto> findProviderProfilesByActorIds(@NonNull Long[] actorIds) {
        return jdbcClient.sql(SELECT + "WHERE pp.actor_id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", actorIds))
                .query(ROW_MAPPER).list();
    }

    private static final List<SortField> SORT_FIELDS = List.of(
            SortField.of(ProviderProfileDto.Fields.id,        "pp.id"),
            SortField.of(ProviderProfileDto.Fields.kind,      "pp.kind"),
            SortField.of(ProviderProfileDto.Fields.createdAt, "pp.created_at",
                    SortField.of(ProviderProfileDto.Fields.id, "pp.id")),
            SortField.of(ProviderProfileDto.Fields.updatedAt, "pp.updated_at",
                    SortField.of(ProviderProfileDto.Fields.id, "pp.id")));

    public List<ProviderProfileDto> findByFilter(@NonNull ProviderProfileFilterDto filter, @NonNull Pageable pageable,
                                                  @NonNull ProviderProfileScope scope, SqlPredicate taxonPredicate) {
        var params = new MapSqlParameterSource();
        String orderBy = buildOrderBy(params, OrderByBuilder.build(pageable.getSort(), SORT_FIELDS), scope);
        String sql = (SELECT + "%s%s%s")
                .formatted(buildWhere(params, filter, scope, taxonPredicate), orderBy, PaginationSqlBuilder.pageLimit(params, pageable));
        return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).list();
    }

    public Long countByFilter(@NonNull ProviderProfileFilterDto filter, @NonNull ProviderProfileScope scope, SqlPredicate taxonPredicate) {
        var params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM provider_profile pp%s"
                .formatted(buildWhere(params, filter, scope, taxonPredicate));
        return jdbcClient.sql(sql).paramSource(params).query(Long.class).single();
    }

    private static String buildOrderBy(MapSqlParameterSource params, String userOrderBy, ProviderProfileScope scope) {
        List<String> clauses = new ArrayList<>();
        List<Set<Long>> groups = scope.pinnedGroups();
        if (!groups.isEmpty()) {
            StringBuilder pinned = new StringBuilder("CASE");
            for (int i = 0; i < groups.size(); i++) {
                params.addValue("pinned" + i, groups.get(i).toArray(new Long[0]));
                pinned.append(" WHEN pp.id = ANY(:pinned").append(i).append(") THEN ").append(i);
            }
            pinned.append(" ELSE ").append(scope.pinnedAfterRest() ? -1 : groups.size()).append(" END");
            clauses.add(pinned.toString());
        }
        if (!userOrderBy.isEmpty()) clauses.add(userOrderBy.substring(" ORDER BY ".length()));
        if (!userOrderBy.contains("pp.id")) clauses.add("pp.id DESC");
        return " ORDER BY " + String.join(", ", clauses);
    }

    private static String buildWhere(MapSqlParameterSource params, ProviderProfileFilterDto filter, ProviderProfileScope scope,
                                     SqlPredicate taxonPredicate) {
        List<String> conditions = new ArrayList<>();
        if (scope.onlyIds() != null) {
            params.addValue("allowedIds", scope.onlyIds().toArray(new Long[0]));
            conditions.add("pp.id = ANY(:allowedIds)");
        }
        if (taxonPredicate != null) {
            params.addValues(taxonPredicate.params());
            conditions.add(taxonPredicate.asCondition());
        }
        String dynamic = FILTER.build(params, filter);
        if (!dynamic.isBlank()) conditions.add(dynamic);
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    public void delete(@NonNull Long id, Long version) {
        int updated = jdbcClient.sql("DELETE FROM provider_profile WHERE id = :id AND version = :version")
                .paramSource(new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("version", version))
                .update();
        if (updated == 0) {
            throw new StaleWriteException("ProviderProfile " + id + " was modified by another session");
        }
    }

    /** Builds, without running it, the EXISTS restriction that locks the profile row FOR SHARE until the caller's transaction ends. */
    public SqlPredicate existsPredicate(@NonNull SqlColumn profileId) {
        return new SqlPredicate("EXISTS (SELECT 1 FROM provider_profile pp WHERE pp.id = " + profileId.sql() + " FOR SHARE)", Map.of());
    }

    public List<Long> findExistingIds(@NonNull Long[] ids) {
        return jdbcClient.sql("SELECT id FROM provider_profile WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(Long.class)
                .list();
    }

    public Set<Long> findOwnerIds(@NonNull Set<Long> userIds) {
        return Set.copyOf(jdbcClient.sql("SELECT DISTINCT actor_id FROM provider_profile WHERE actor_id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", userIds.toArray(new Long[0])))
                .query(Long.class)
                .list());
    }

    /** Writes created_via with its own statement, so an ordinary save never changes it. */
    public void updateCreationChannel(@NonNull Long id, @NonNull CreationChannel channel) {
        int updated = jdbcClient.sql("UPDATE provider_profile SET created_via = :channel WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("channel", channel.name()))
                .update();
        if (updated == 0) {
            throw new IllegalStateException("No provider_profile row for id=" + id);
        }
    }

    public Optional<CreationChannel> findCreationChannel(@NonNull Long id) {
        return jdbcClient.sql("SELECT created_via FROM provider_profile WHERE id = :id")
                .paramSource(new MapSqlParameterSource("id", id))
                .query(String.class).optional()
                .map(CreationChannel::valueOf);
    }

}
