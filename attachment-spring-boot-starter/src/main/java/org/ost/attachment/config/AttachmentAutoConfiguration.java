package org.ost.attachment.config;

import liquibase.integration.spring.SpringLiquibase;
import org.ost.attachment.services.AttachmentCleanupService;
import org.ost.platform.core.config.CleanupProperties;
import org.ost.platform.attachment.spi.AttachmentAuditPort;
import org.ost.platform.attachment.spi.AttachmentPort;
import org.ost.platform.core.ComponentFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.support.CronTrigger;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.util.TimeZone;

/**
 * Auto-configures the attachment module -- its own Liquibase migration, the shared
 * {@code attachmentObjectMapper} bean, the scheduled cleanup trigger, and the
 * {@code AttachmentPort}/{@code AttachmentAuditPort} component factory beans.
 */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@ComponentScan({"org.ost.attachment.services", "org.ost.attachment.spi", "org.ost.attachment.util", "org.ost.attachment.repository"})
@EnableJdbcRepositories(basePackages = "org.ost.attachment.repository")
@EnableConfigurationProperties(CleanupProperties.class)
@Import(AttachmentS3Config.class)
public class AttachmentAutoConfiguration {

    @Bean("attachmentObjectMapper")
    @ConditionalOnMissingBean(name = "attachmentObjectMapper")
    ObjectMapper attachmentObjectMapper() {
        return JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    @Bean("attachmentLiquibase")
    @ConditionalOnMissingBean(name = "attachmentLiquibase")
    public SpringLiquibase attachmentLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/attachment-changelog/db.attachment-changelog-master.xml");
        return liq;
    }

    @Bean
    SchedulingConfigurer attachmentCleanupScheduler(AttachmentCleanupService cleanupService,
                                                    CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                cleanupService::cleanup,
                new CronTrigger(cleanupProperties.cronExpression(),
                                TimeZone.getTimeZone(cleanupProperties.timezone())));
    }

    @Bean @ConditionalOnMissingBean
    public ComponentFactory<AttachmentPort> attachmentPortFactory(ObjectProvider<AttachmentPort> p) {
        return new ComponentFactory<>(p);
    }

    @Bean @ConditionalOnMissingBean
    public ComponentFactory<AttachmentAuditPort> attachmentAuditPortFactory(ObjectProvider<AttachmentAuditPort> p) {
        return new ComponentFactory<>(p);
    }

}
