package org.ost.integrationtests.level1.counter;

import org.junit.jupiter.api.BeforeEach;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The counter of the installed {@code CounterPort}, kept in a real Postgres, keeps the promises of {@link CounterContract}. */
@SpringBootTest(classes = {
        CounterAutoConfiguration.class,
        RepositoryTestSupport.class
}, properties = "marketplace.rate-limit.shared=true")
class DatabaseCounterContractTest extends AbstractPostgresIntegrationTest implements CounterContract {

    @Autowired private CounterPort counterPort;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Override
    public Counter newCounter(CounterDefinition definition) {
        return counterPort.counter(definition);
    }
}
