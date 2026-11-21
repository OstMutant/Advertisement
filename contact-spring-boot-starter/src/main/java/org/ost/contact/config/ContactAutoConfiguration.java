package org.ost.contact.config;

import liquibase.integration.spring.SpringLiquibase;
import lombok.extern.slf4j.Slf4j;
import org.ost.contact.services.ContactService;
import org.ost.platform.contact.spi.ContactPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.config.CleanupProperties;
import org.springframework.beans.factory.ObjectProvider;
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

/** Auto-configures the Contact domain -- its own Liquibase migration, the retention-based cleanup scheduler, and the {@code ContactPort} component factory bean. */
@Slf4j
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@ComponentScan({"org.ost.contact.spi", "org.ost.contact.services", "org.ost.contact.repository"})
@EnableJdbcRepositories(basePackages = "org.ost.contact.repository")
@EnableConfigurationProperties(CleanupProperties.class)
@EnableScheduling
public class ContactAutoConfiguration {

    @Bean("contactLiquibase")
    @ConditionalOnMissingBean(name = "contactLiquibase")
    public SpringLiquibase contactLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/contact-changelog/contact-changelog-master.xml");
        return liq;
    }

    @Bean
    SchedulingConfigurer contactCleanupScheduler(ContactService contactService,
                                                 CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                () -> {
                    log.info("Contact cleanup started, retention = {} days", cleanupProperties.retentionDays());
                    contactService.cleanup(cleanupProperties.retentionDays());
                    log.info("Contact cleanup finished");
                },
                new CronTrigger(cleanupProperties.cronExpression(),
                                TimeZone.getTimeZone(cleanupProperties.timezone())));
    }

    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<ContactPort> contactPortFactory(ObjectProvider<ContactPort> p) {
        return new ComponentFactory<>(p);
    }
}
