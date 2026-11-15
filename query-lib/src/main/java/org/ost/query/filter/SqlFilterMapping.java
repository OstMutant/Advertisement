package org.ost.query.filter;

/** Pairs a filter property name (the SQL named parameter) with the SQL expression it applies to; SqlFilterBinding extends it. */
public interface SqlFilterMapping {

    String filterProperty();

    String sqlExpression();
}
