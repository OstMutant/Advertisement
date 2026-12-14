package org.ost.integrationtests;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the shared Postgres container starts and a Liquibase changelog applies to it, without a Spring context. */
class PostgresContainerSmokeTest extends AbstractPostgresIntegrationTest {

    @Test
    void containerStartsAndChangelogApplies() throws Exception {
        try (Connection connection = POSTGRES.createConnection("")) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));
            // Liquibase.close() would close this connection, which the verification query below still needs.
            new Liquibase("db/integration-tests-changelog/smoke-changelog.xml",
                    new ClassLoaderResourceAccessor(), database).update();

            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM smoke_test")) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getInt(1)).isZero();
            }
        }
    }
}
