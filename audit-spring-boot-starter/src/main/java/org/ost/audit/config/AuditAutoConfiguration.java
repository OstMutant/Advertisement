package org.ost.audit.config;

import liquibase.integration.spring.SpringLiquibase;
import org.ost.platform.audit.spi.AuditDomainHook;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.config.CleanupProperties;
import org.ost.platform.core.spi.CurrentActorHook;
import org.ost.audit.services.AuditCleanupService;
import org.ost.audit.services.AuditReadService;
import org.ost.audit.services.DefaultAuditPort;
import org.ost.audit.repository.AuditLogRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.ost.platform.core.ComponentFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.support.CronTrigger;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.util.TimeZone;

/**
 * Auto-configures the audit subsystem -- write-side capture, read-side query services, scheduled
 * cleanup, and the {@link AuditPort} bean -- whenever a {@link DataSource} is on the classpath.
 */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@ComponentScan({"org.ost.audit.services", "org.ost.audit.repository"})
@EnableJdbcRepositories(basePackages = "org.ost.audit.repository")
@EnableConfigurationProperties(CleanupProperties.class)
public class AuditAutoConfiguration {

    @Bean("auditObjectMapper")
    @ConditionalOnMissingBean(name = "auditObjectMapper")
    ObjectMapper auditObjectMapper() {
        // Snapshots stored before schemaVersion existed lack it; Jackson 3 would reject the missing primitive.
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .build();
    }

    @Bean
    SchedulingConfigurer auditCleanupScheduler(AuditCleanupService cleanupService,
                                               CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                cleanupService::cleanup,
                new CronTrigger(cleanupProperties.cronExpression(),
                                TimeZone.getTimeZone(cleanupProperties.timezone())));
    }

    @Bean("auditLiquibase")
    @ConditionalOnMissingBean(name = "auditLiquibase")
    public SpringLiquibase auditLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/audit-changelog/audit-changelog-master.xml");
        return liq;
    }

    @Bean
    @ConditionalOnMissingBean(AuditPort.class)
    DefaultAuditPort defaultAuditPort(AuditLogRepository auditLogRepository,
                                      CurrentActorHook currentActorHook,
                                      AuditDomainHook auditDomainHook,
                                      AuditReadService auditReadService) {
        return new DefaultAuditPort(auditLogRepository, currentActorHook, auditDomainHook, auditReadService);
    }

    @Bean @ConditionalOnMissingBean
    public ComponentFactory<AuditPort> auditPortFactory(ObjectProvider<AuditPort> p) {
        return new ComponentFactory<>(p);
    }

}
