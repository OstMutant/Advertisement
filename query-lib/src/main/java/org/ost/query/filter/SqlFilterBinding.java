package org.ost.query.filter;

/** Maps one filter DTO field to a SqlCondition, returning null when the field is absent. */
public interface SqlFilterBinding<F, R> extends SqlFilterMapping {

    SqlCondition<R> getCondition(F value);
}
