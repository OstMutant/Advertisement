package org.ost.counter.config;

import liquibase.integration.spring.SpringLiquibase;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

import javax.sql.DataSource;

/** Auto-configures the Counter module: its migration always, the database counters only when the shared switch is on. */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@EnableJdbcRepositories(basePackages = "org.ost.counter.repository")
@Import(SharedCounterConfig.class)
public class CounterAutoConfiguration {

    @Bean("counterLiquibase")
    @ConditionalOnMissingBean(name = "counterLiquibase")
    public SpringLiquibase counterLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/counter-changelog/counter-changelog-master.xml");
        return liq;
    }
}
