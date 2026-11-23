package org.ost.query.filter;

import lombok.RequiredArgsConstructor;

/** SQL comparison operators; each template's first %s is the SQL expression and the second the named parameter. */
@RequiredArgsConstructor
enum SqlOperator {
    EQUALS          ("%s = :%s"),
    LESS_OR_EQUAL   ("%s <= :%s"),
    GREATER_OR_EQUAL("%s >= :%s"),
    LIKE_IGNORE_CASE("%s ILIKE :%s ESCAPE '\\'"),
    IN              ("%s IN (:%s)"),
    ANY_OF          ("%s = ANY(:%s)");

    private final String template;

    public String formatClause(String sqlExpression, String filterProperty) {
        return template.formatted(sqlExpression, filterProperty);
    }
}
