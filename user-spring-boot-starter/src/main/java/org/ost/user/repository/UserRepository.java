package org.ost.user.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.model.EmailAddress;
import org.ost.platform.user.model.Role;
import org.ost.query.filter.SqlBoundFilter;
import org.ost.query.filter.SqlCondition;
import org.ost.query.filter.SqlFilterBuilder;
import org.ost.query.sort.OrderByBuilder;
import org.ost.query.sort.PaginationSqlBuilder;
import org.ost.query.sort.SortField;
import org.ost.user.entity.User;
import org.ost.user.entity.UserEditableFields;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.ost.platform.user.dto.UserFilterDto.Fields.*;
import static org.ost.query.filter.SqlCondition.*;

/** Bespoke {@code JdbcClient} queries and advisory locks for {@code user_information}; trivial CRUD delegates to {@link UserCrudRepository} and the editable-fields repository. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class UserRepository {

    private static final RowMapper<User> ROW_MAPPER = (rs, _) -> {
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        return User.builder()
                .id(rs.getObject("id", Long.class))
                .name(rs.getString("name"))
                .email(rs.getString("email"))
                .role(Role.valueOf(rs.getString("role")))
                .passwordHash(rs.getString("password_hash"))
                .createdAt(createdAt != null ? createdAt.toInstant() : null)
                .updatedAt(updatedAt != null ? updatedAt.toInstant() : null)
                .version(rs.getObject("version", Long.class))
                .build();
    };

    private static final SqlFilterBuilder<UserFilterDto> FILTER = new SqlFilterBuilder<>(List.of(
            SqlBoundFilter.of(name,           "u.name",       (m, v) -> like(m, v.getName())),
            SqlBoundFilter.of(email,          "u.email",      (m, v) -> like(m, v.getEmail())),
            SqlBoundFilter.of(roles,          "u.role",       (m, v) -> inSet(m, v.getRoles())),
            SqlBoundFilter.of(createdAtStart, "u.created_at", (m, v) -> after(m, v.getCreatedAtStart())),
            SqlBoundFilter.of(createdAtEnd,   "u.created_at", (m, v) -> before(m, v.getCreatedAtEnd())),
            SqlBoundFilter.of(updatedAtStart, "u.updated_at", (m, v) -> after(m, v.getUpdatedAtStart())),
            SqlBoundFilter.of(updatedAtEnd,   "u.updated_at", (m, v) -> before(m, v.getUpdatedAtEnd())),
            SqlBoundFilter.of(startId,        "u.id",         (m, v) -> after(m, v.getStartId())),
            SqlBoundFilter.of(endId,          "u.id",         (m, v) -> before(m, v.getEndId()))
    ));

    private static final SqlFilterBuilder<String> EMAIL_FILTER = new SqlFilterBuilder<>(List.of(
            SqlBoundFilter.of(email, "u.email", SqlCondition::equalsTo)
    ));

    private static final long REGISTRATION_LOCK_KEY = 7_405_902_118L;
    private static final long ADMINISTRATOR_LOCK_KEY = 7_405_902_119L;

    private final JdbcClient jdbcClient;
    private final UserCrudRepository crud;
    private final UserEditableFieldsCrudRepository editableFieldsCrud;

    public User save(@NonNull User user) {
        try {
            return crud.save(user);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleWriteException("User " + user.getId() + " was modified by another session", e);
        }
    }
    public Optional<User> findById(@NonNull Long id)    { return crud.findById(id); }
    public void deleteById(@NonNull Long id)            { crud.deleteById(id); }

    public Optional<User> findActiveById(@NonNull Long id) {
        return jdbcClient.sql("SELECT id, name, email, role, password_hash, created_at, updated_at, version FROM user_information WHERE id = :id AND deleted_at IS NULL")
                .paramSource(new MapSqlParameterSource("id", id))
                .query(ROW_MAPPER)
                .optional();
    }

    private static final List<SortField> SORT_FIELDS = List.of(
            SortField.of(UserDto.Fields.id,        "u.id"),
            SortField.of(UserDto.Fields.name,      "u.name",  SortField.of(UserDto.Fields.id, "u.id")),
            SortField.of(UserDto.Fields.email,     "u.email", SortField.of(UserDto.Fields.id, "u.id")),
            SortField.of(UserDto.Fields.role,      "u.role",  SortField.of(UserDto.Fields.id, "u.id")),
            SortField.of(UserDto.Fields.createdAt, "u.created_at", SortField.of(UserDto.Fields.id, "u.id")),
            SortField.of(UserDto.Fields.updatedAt, "u.updated_at", SortField.of(UserDto.Fields.id, "u.id")));

    public List<User> findByFilter(@NonNull UserFilterDto filter, @NonNull Pageable pageable) {
        var params = new MapSqlParameterSource();
        String orderBy = OrderByBuilder.build(pageable.getSort(), SORT_FIELDS);
        String sql = "SELECT id, name, email, role, password_hash, created_at, updated_at, version FROM user_information u WHERE u.deleted_at IS NULL%s%s%s"
                .formatted(FILTER.build(params, filter, " AND "), orderBy, PaginationSqlBuilder.pageLimit(params, pageable));
        return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).list();
    }

    public Long countByFilter(@NonNull UserFilterDto filter) {
        var params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM user_information u WHERE u.deleted_at IS NULL%s".formatted(FILTER.build(params, filter, " AND "));
        return jdbcClient.sql(sql).paramSource(params).query(Long.class).single();
    }

    /** Serializes registrations until the transaction ends, so the check of each limit and its record are one critical section. */
    public void lockRegistrations() {
        jdbcClient.sql("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) AS t")
                .param("key", REGISTRATION_LOCK_KEY)
                .query(Integer.class).single();
    }

    /** Serializes every change that can reduce the set of active administrators until the transaction ends, so the count read after it is not stale. */
    public void lockAdministrators() {
        jdbcClient.sql("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) AS t")
                .param("key", ADMINISTRATOR_LOCK_KEY)
                .query(Integer.class).single();
    }

    public long countActiveAdministratorsExcluding(@NonNull Long id) {
        return jdbcClient.sql("SELECT COUNT(*) FROM user_information WHERE role = 'ADMIN' AND deleted_at IS NULL AND id <> :id")
                .param("id", id)
                .query(Long.class).single();
    }

    public List<Long> findIdsByName(@NonNull String name) {
        var params = new MapSqlParameterSource();
        String sql = "SELECT u.id FROM user_information u%s"
                .formatted(FILTER.build(params, UserFilterDto.builder().name(name).build(), " WHERE "));
        return jdbcClient.sql(sql).paramSource(params).query(Long.class).list();
    }

    public Optional<User> findByEmail(@NonNull EmailAddress email) {
        var params = new MapSqlParameterSource();
        String sql = "SELECT id, name, email, role, password_hash, created_at, updated_at, version FROM user_information u WHERE u.deleted_at IS NULL%s"
                .formatted(EMAIL_FILTER.build(params, email.value(), " AND "));
        return jdbcClient.sql(sql).paramSource(params).query(ROW_MAPPER).optional();
    }

    /** Whether any account has the e-mail, a soft-deleted one too, as the unique constraint counts them. */
    public boolean existsByEmail(@NonNull EmailAddress email) {
        return crud.existsByEmail(email.value());
    }

    public int softDelete(@NonNull Long id, @NonNull Long deletedByUserId) {
        return jdbcClient.sql("UPDATE user_information SET deleted_at = NOW(), deleted_by = :deletedBy WHERE id = :id AND deleted_at IS NULL")
                  .paramSource(new MapSqlParameterSource()
                          .addValue("id",        id)
                          .addValue("deletedBy", deletedByUserId))
                  .update();
    }

    public Set<Long> findDeletedIds(@NonNull Long[] ids) {
        return Set.copyOf(jdbcClient.sql("SELECT id FROM user_information WHERE id = ANY(:ids) AND deleted_at IS NOT NULL")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(Long.class)
                .list());
    }

    public List<Long> findIdsDeletedOlderThan(int days) {
        return jdbcClient.sql("SELECT id FROM user_information WHERE deleted_at < NOW() - MAKE_INTERVAL(days => :days)")
                .paramSource(new MapSqlParameterSource("days", days))
                .query(Long.class)
                .list();
    }

    public void updateProfile(@NonNull UserProfileDto dto) {
        try {
            editableFieldsCrud.save(UserEditableFields.builder()
                    .id(dto.id())
                    .name(dto.name())
                    .role(dto.role())
                    .version(dto.version())
                    .build());
        } catch (OptimisticLockingFailureException e) {
            throw new StaleWriteException("User " + dto.id() + " was modified by another session", e);
        }
    }

    public List<Long> findExistingIds(@NonNull Long[] ids) {
        return jdbcClient.sql("SELECT id FROM user_information WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(Long.class)
                .list();
    }

    public Map<Long, String> findActorNames(@NonNull Long[] ids) {
        return jdbcClient.sql("SELECT id, name FROM user_information WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query((rs, _) -> Map.entry(rs.getObject("id", Long.class), rs.getString("name")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public List<User> findByIds(@NonNull Long[] ids) {
        return jdbcClient.sql("SELECT id, name, email, role, password_hash, created_at, updated_at, version FROM user_information WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource("ids", ids))
                .query(ROW_MAPPER)
                .list();
    }
}
