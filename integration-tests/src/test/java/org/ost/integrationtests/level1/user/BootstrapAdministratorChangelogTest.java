package org.ost.integrationtests.level1.user;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.user.config.RegistrationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the one-time administrator changeset of the user changelog on a database of its own: it creates the account once, with its preferences row, and only when an administrator is configured. */
class BootstrapAdministratorChangelogTest extends AbstractPostgresIntegrationTest {

    private static final String PASSWORD = "s3cret-pass";

    @Test
    void configuredAdministrator_isCreatedWithItsPreferencesAndCanAuthenticate() throws Exception {
        String database = createDatabase();
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);

        migrate(database, new RegistrationProperties("Boss@Example.com", hash, 10).bootstrapAdministratorChangeLogParameters());

        JdbcClient jdbc = jdbcOf(database);
        assertThat(jdbc.sql("SELECT count(*) FROM user_information").query(Long.class).single()).isEqualTo(1L);
        Map<String, Object> admin = jdbc.sql("SELECT id, name, email, role, password_hash, deleted_at FROM user_information").query().singleRow();
        assertThat(admin).containsEntry("name", "Administrator").containsEntry("email", "boss@example.com").containsEntry("role", "ADMIN");
        assertThat(admin.get("deleted_at")).isNull();
        assertThat(PasswordEncoderFactories.createDelegatingPasswordEncoder().matches(PASSWORD, (String) admin.get("password_hash"))).isTrue();
        assertThat(jdbc.sql("SELECT settings->>'adsPageSize' FROM user_preferences WHERE actor_id = :id")
                .param("id", admin.get("id")).query(String.class).single()).isEqualTo("20");
    }

    @Test
    void noAdministratorConfigured_createsNoAccount() throws Exception {
        String database = createDatabase();

        migrate(database, new RegistrationProperties("", "", 10).bootstrapAdministratorChangeLogParameters());

        JdbcClient jdbc = jdbcOf(database);
        assertThat(jdbc.sql("SELECT count(*) FROM user_information").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM user_preferences").query(Long.class).single()).isZero();
    }

    @Test
    void secondRunWithAnotherAddress_keepsTheFirstAdministratorOnly() throws Exception {
        String database = createDatabase();
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        migrate(database, new RegistrationProperties("first@example.com", hash, 10).bootstrapAdministratorChangeLogParameters());

        migrate(database, new RegistrationProperties("second@example.com", hash, 10).bootstrapAdministratorChangeLogParameters());

        assertThat(jdbcOf(database).sql("SELECT email FROM user_information").query(String.class).list()).containsExactly("first@example.com");
    }

    private static String createDatabase() throws Exception {
        String name = "bootstrap_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = POSTGRES.createConnection(""); Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        return name;
    }

    private static String urlOf(String database) {
        return POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database);
    }

    private static JdbcClient jdbcOf(String database) {
        return JdbcClient.create(new DriverManagerDataSource(urlOf(database), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    private static void migrate(String database, Map<String, String> parameters) throws Exception {
        try (Connection connection = DriverManager.getConnection(urlOf(database), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            Database liquibaseDatabase = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
            Liquibase liquibase = new Liquibase("db/user-changelog/user-changelog-master.xml", new ClassLoaderResourceAccessor(), liquibaseDatabase);
            parameters.forEach(liquibase::setChangeLogParameter);
            liquibase.update();
        }
    }
}
