package org.ost.marketplace.fixture;

import org.ost.platform.core.model.SqlPredicate;

import java.util.Map;

/** Fixture outside any starter repository package that constructs a SqlPredicate. */
public class SqlPredicateOutsideRepositoryFixture {

    public SqlPredicate build() {
        return new SqlPredicate("x.id IS NULL", Map.of());
    }
}
