package org.ost.counter.config;

import liquibase.integration.spring.SpringLiquibase;
import org.ost.counter.services.CounterCleanupService;
import org.ost.platform.core.config.CleanupProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.support.CronTrigger;

import javax.sql.DataSource;
import java.util.TimeZone;

/** Auto-configures the Counter module: its migration, the database counters, their port and the cleanup of expired rows. */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@EnableJdbcRepositories(basePackages = "org.ost.counter.repository")
@ComponentScan({"org.ost.counter.spi", "org.ost.counter.services", "org.ost.counter.repository"})
@EnableConfigurationProperties(CleanupProperties.class)
@EnableScheduling
public class CounterAutoConfiguration {

    @Bean
    SchedulingConfigurer counterCleanupScheduler(CounterCleanupService cleanupService, CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                cleanupService::cleanup,
                new CronTrigger(cleanupProperties.cronExpression(), TimeZone.getTimeZone(cleanupProperties.timezone())));
    }

    @Bean("counterLiquibase")
    @ConditionalOnMissingBean(name = "counterLiquibase")
    public SpringLiquibase counterLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/counter-changelog/counter-changelog-master.xml");
        return liq;
    }
}
