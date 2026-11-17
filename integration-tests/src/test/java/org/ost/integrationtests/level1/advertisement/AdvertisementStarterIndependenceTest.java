package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.Test;
import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The advertisement starter starts and creates its own schema without the user starter on the classpath. */
@SpringBootTest(classes = {
        AdvertisementAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AdvertisementStarterIndependenceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void contextStartsAndTheAdvertisementTableExistsWithoutTheUserStarter() {
        assertThat(jdbcClient.sql("SELECT to_regclass('advertisement') IS NOT NULL").query(Boolean.class).single()).isTrue();
    }
}
