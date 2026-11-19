package org.ost.taxon.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.query.sort.OrderByBuilder;
import org.ost.query.sort.PaginationSqlBuilder;
import org.ost.query.sort.SortField;
import org.ost.taxon.entities.Taxon;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Bespoke {@code JdbcClient} queries for {@code taxon} (soft-delete-aware filtering/sorting); trivial CRUD delegates to {@link TaxonCrudRepository}. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class TaxonRepository {

    private static final RowMapper<Taxon> ROW_MAPPER = (rs, _) -> {
        String    typeName  = rs.getString("type");
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        Timestamp deletedAt = rs.getTimestamp("deleted_at");
        return Taxon.builder()
                    .id(rs.getObject("id", Long.class))
                    .type(typeName == null ? null : TaxonType.valueOf(typeName))
                    .code(rs.getString("code"))
                    .deletedAt(deletedAt != null ? deletedAt.toInstant() : null)
                    .deletedBy(rs.getObject("deleted_by", Long.class))
                    .createdAt(createdAt != null ? createdAt.toInstant() : null)
                    .updatedAt(updatedAt != null ? updatedAt.toInstant() : null)
                    .createdBy(rs.getObject("created_by", Long.class))
                    .updatedBy(rs.getObject("updated_by", Long.class))
                    .version(rs.getObject("version", Long.class))
                    .build();
    };

    private static final List<SortField> SORT_FIELDS = List.of(
            SortField.of(Taxon.Fields.id,        "t.id"),
            SortField.of(Taxon.Fields.createdAt, "t.created_at", SortField.of(Taxon.Fields.id, "t.id")),
            SortField.of(Taxon.Fields.updatedAt, "t.updated_at", SortField.of(Taxon.Fields.id, "t.id")));

    private final TaxonCrudRepository crud;
    private final JdbcClient          jdbcClient;

    public Taxon save(@NonNull Taxon taxon) {
        try {
            return crud.save(taxon);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleWriteException("Taxon " + taxon.getId() + " was modified by another session", e);
        }
    }

    public Optional<Taxon> findById(@NonNull Long id) {
        return crud.findById(id);
    }

    public List<Taxon> findAllByType(@NonNull TaxonType type, @NonNull TaxonFilter filter, @NonNull Pageable pageable) {
        var    params  = new MapSqlParameterSource().addValue("type", type.name());
        String deleted = filter.showDeleted() ? "" : " AND t.deleted_at IS NULL";
        String orderBy = OrderByBuilder.build(pageable.getSort(), SORT_FIELDS);
        return jdbcClient.sql("""
                        SELECT t.id, t.type, t.code, t.deleted_at, t.deleted_by, t.created_at, t.updated_at,
                               t.created_by, t.updated_by, t.version
                        FROM taxon t
                        WHERE t.type = :type
                        """ + deleted + " " + orderBy + PaginationSqlBuilder.pageLimit(params, pageable))
                         .paramSource(params)
                         .query(ROW_MAPPER)
                         .list();
    }

    public List<Taxon> findByIds(@NonNull Set<Long> ids) {
        return jdbcClient.sql("""
                        SELECT id, type, code, deleted_at, deleted_by, created_at, updated_at, created_by, updated_by, version
                        FROM taxon
                        WHERE id = ANY(:ids)
                        """)
                         .paramSource(new MapSqlParameterSource("ids", ids.toArray(new Long[0])))
                         .query(ROW_MAPPER)
                         .list();
    }

    public void softDelete(@NonNull Long id, Long actorId, Long version) {
        int updated = jdbcClient.sql("""
                        UPDATE taxon SET deleted_at = NOW(), deleted_by = :deletedBy, version = version + 1
                        WHERE id = :id AND version = :version AND deleted_at IS NULL
                        """)
                  .paramSource(new MapSqlParameterSource()
                          .addValue("id",        id)
                          .addValue("deletedBy", actorId)
                          .addValue("version",   version))
                  .update();
        if (updated == 0) {
            throw new StaleWriteException("Taxon " + id + " was modified by another session");
        }
    }

    /** Returns how many rows were restored: zero when the taxon is not deleted, so two concurrent restores restore it once. */
    public int restore(@NonNull Long id) {
        return jdbcClient.sql("UPDATE taxon SET deleted_at = NULL, deleted_by = NULL, version = version + 1 WHERE id = :id AND deleted_at IS NOT NULL")
                  .paramSource(new MapSqlParameterSource("id", id))
                  .update();
    }

    /** The type of each existing taxon among the ids, soft-deleted rows included; an id with no row is absent from the result. */
    public Map<Long, TaxonType> findTypesByIds(@NonNull Set<Long> ids) {
        return jdbcClient.sql("SELECT id, type FROM taxon WHERE id = ANY(:ids)")
                         .paramSource(new MapSqlParameterSource("ids", ids.toArray(new Long[0])))
                         .query((rs, _) -> Map.entry(rs.getLong("id"), TaxonType.valueOf(rs.getString("type"))))
                         .list().stream()
                         .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public Set<Long> findExistingIds(@NonNull Set<Long> ids) {
        return new HashSet<>(jdbcClient.sql("SELECT id FROM taxon WHERE id = ANY(:ids)")
                         .paramSource(new MapSqlParameterSource("ids", ids.toArray(new Long[0])))
                         .query(Long.class)
                         .list());
    }
}
