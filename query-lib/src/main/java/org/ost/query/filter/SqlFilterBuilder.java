package org.ost.query.filter;

import lombok.NonNull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Translates a filter DTO into an AND-joined WHERE fragment and its named parameters, skipping null conditions. */
public class SqlFilterBuilder<F> {

    protected final List<SqlFilterBinding<F, ?>> bindings;

    public SqlFilterBuilder(@NonNull List<SqlFilterBinding<F, ?>> bindings) {
        this.bindings = List.copyOf(bindings);
    }

    public String build(@NonNull MapSqlParameterSource params, @NonNull F filter, @NonNull String prefix) {
        String dynamic = build(params, filter);
        return dynamic.isBlank() ? "" : prefix + dynamic;
    }

    public String build(@NonNull MapSqlParameterSource params, @NonNull F filter) {
        List<SqlCondition<?>> sqlConditions = bindings.stream()
                .<SqlCondition<?>>map(r -> r.getCondition(filter))
                .filter(Objects::nonNull)
                .toList();
        toParams(sqlConditions).forEach(params::addValue);
        return toSql(sqlConditions);
    }

    private String toSql(List<SqlCondition<?>> sqlConditions) {
        return sqlConditions.stream()
                .map(SqlCondition::getConditionClause)
                .collect(Collectors.joining(" AND "));
    }

    private Map<String, Object> toParams(List<SqlCondition<?>> sqlConditions) {
        return sqlConditions.stream().collect(Collectors.toMap(SqlCondition::filterProperty, SqlCondition::value,
                (a, b) -> { throw new IllegalStateException("Duplicate filterProperty in SqlFilterBuilder bindings"); }));
    }
}
