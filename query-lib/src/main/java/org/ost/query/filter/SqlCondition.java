package org.ost.query.filter;

import org.springframework.util.CollectionUtils;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.function.Function;

/** A resolved WHERE condition; factory methods return null for an absent value (for like(), also a blank text) or an empty collection so SqlFilterBuilder skips it. */
public record SqlCondition<R>(
        String sqlExpression,
        String filterProperty,
        R value,
        SqlOperator operator
) {

    static <R> SqlCondition<R> of(String sqlExpression, String filterProperty, R value, SqlOperator operator) {
        return new SqlCondition<>(sqlExpression, filterProperty, value, operator);
    }

    public String getConditionClause() {
        return operator.formatClause(sqlExpression, filterProperty);
    }

    // A blank value filters nothing; LIKE metacharacters are escaped before wrapping, backslash first -- see .claude/nav/adr-index.md.
    public static SqlCondition<String> like(SqlFilterMapping filterMapping, String value) {
        if (value != null && value.isBlank()) {
            return null;
        }
        return applyIfPresent(filterMapping, value, SqlOperator.LIKE_IGNORE_CASE, v -> {
            String escaped = v.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            return "%" + escaped + "%";
        });
    }

    public static SqlCondition<String> equalsTo(SqlFilterMapping filterMapping, String value) {
        return applyIfPresent(filterMapping, value, SqlOperator.EQUALS, Function.identity());
    }

    public static SqlCondition<Long> equalsTo(SqlFilterMapping filterMapping, Long value) {
        return applyIfPresent(filterMapping, value, SqlOperator.EQUALS, Function.identity());
    }

    public static SqlCondition<Timestamp> after(SqlFilterMapping filterMapping, Instant value) {
        return applyIfPresent(filterMapping, value, SqlOperator.GREATER_OR_EQUAL, Timestamp::from);
    }

    public static SqlCondition<Timestamp> before(SqlFilterMapping filterMapping, Instant value) {
        return applyIfPresent(filterMapping, value, SqlOperator.LESS_OR_EQUAL, Timestamp::from);
    }

    public static SqlCondition<Long> after(SqlFilterMapping filterMapping, Long value) {
        return applyIfPresent(filterMapping, value, SqlOperator.GREATER_OR_EQUAL, Function.identity());
    }

    public static SqlCondition<Long> before(SqlFilterMapping filterMapping, Long value) {
        return applyIfPresent(filterMapping, value, SqlOperator.LESS_OR_EQUAL, Function.identity());
    }

    public static <E extends Enum<E>> SqlCondition<Collection<String>> inSet(
            SqlFilterMapping filterMapping, Set<E> values) {
        return applyIfNotEmpty(filterMapping, values, SqlOperator.IN, v -> v.stream().map(Enum::name).toList());
    }

    // Array bind via = ANY() instead of IN(:set) to avoid unbounded placeholder expansion for large id sets.
    public static SqlCondition<Long[]> anyOf(SqlFilterMapping filterMapping, Set<Long> values) {
        return applyIfNotEmpty(filterMapping, values, SqlOperator.ANY_OF, v -> v.toArray(new Long[0]));
    }

    private static <I1, R1> SqlCondition<R1> applyIfPresent(SqlFilterMapping filterMapping, I1 value,
                                                            SqlOperator operator,
                                                            Function<I1, R1> valueMapper) {
        return value != null
                ? SqlCondition.of(filterMapping.sqlExpression(), filterMapping.filterProperty(),
                valueMapper.apply(value), operator)
                : null;
    }

    private static <I1 extends Collection<?>, R1> SqlCondition<R1> applyIfNotEmpty(SqlFilterMapping filterMapping, I1 value,
                                                            SqlOperator operator,
                                                            Function<I1, R1> valueMapper) {
        return !CollectionUtils.isEmpty(value)
                ? SqlCondition.of(filterMapping.sqlExpression(), filterMapping.filterProperty(),
                valueMapper.apply(value), operator)
                : null;
    }
}
