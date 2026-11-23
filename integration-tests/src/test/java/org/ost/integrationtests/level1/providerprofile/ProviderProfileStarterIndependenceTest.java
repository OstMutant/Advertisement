package org.ost.integrationtests.level1.providerprofile;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The provider profile starter starts and creates its own schema without the user starter on the classpath. */
@SpringBootTest(classes = {
        ProviderProfileAutoConfiguration.class,
        RepositoryTestSupport.class
})
class ProviderProfileStarterIndependenceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void contextStartsAndTheProviderProfileTableExistsWithoutTheUserStarter() {
        assertThat(jdbcClient.sql("SELECT to_regclass('provider_profile') IS NOT NULL").query(Boolean.class).single()).isTrue();
    }
}
