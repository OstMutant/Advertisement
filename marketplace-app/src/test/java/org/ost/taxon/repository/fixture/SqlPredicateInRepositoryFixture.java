package org.ost.taxon.repository.fixture;

import org.ost.platform.core.model.SqlPredicate;

import java.util.Map;

/** Fixture in a starter repository package that constructs a SqlPredicate. */
public class SqlPredicateInRepositoryFixture {

    public SqlPredicate build() {
        return new SqlPredicate("x.id IS NULL", Map.of());
    }
}
