package org.ost.auth.server.config;

import org.ost.auth.server.repository.AuthorizationServerCleanupRepository;
import org.ost.auth.server.services.AuthorizationServerCleanupService;
import org.ost.platform.core.config.CleanupProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.support.CronTrigger;

import java.util.TimeZone;

/** The cleanup job of the sign-in server's tables, on the project's shared cleanup schedule. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnAuthorizationServer
@EnableConfigurationProperties(CleanupProperties.class)
@EnableScheduling
public class AuthorizationServerCleanupConfig {

    @Bean
    public AuthorizationServerCleanupRepository authorizationServerCleanupRepository(JdbcClient jdbcClient) {
        return new AuthorizationServerCleanupRepository(jdbcClient);
    }

    @Bean
    public AuthorizationServerCleanupService authorizationServerCleanupService(AuthorizationServerCleanupRepository repository,
                                                                               AuthServerProperties properties) {
        return new AuthorizationServerCleanupService(repository, properties);
    }

    @Bean
    SchedulingConfigurer authorizationServerCleanupScheduler(AuthorizationServerCleanupService cleanupService,
                                                             CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                () -> cleanupService.cleanup(cleanupProperties.retentionDays()),
                new CronTrigger(cleanupProperties.cronExpression(), TimeZone.getTimeZone(cleanupProperties.timezone())));
    }
}
