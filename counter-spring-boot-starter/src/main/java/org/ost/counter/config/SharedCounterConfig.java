package org.ost.counter.config;

import org.ost.counter.services.CounterCleanupService;
import org.ost.platform.core.config.CleanupProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.support.CronTrigger;

import java.util.TimeZone;

/** The database counters, their port and the cleanup of expired rows on the project's shared cleanup schedule; present only with the shared switch on. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnRateLimitShared
@ComponentScan({"org.ost.counter.spi", "org.ost.counter.services", "org.ost.counter.repository"})
@EnableConfigurationProperties(CleanupProperties.class)
@EnableScheduling
public class SharedCounterConfig {

    @Bean
    SchedulingConfigurer counterCleanupScheduler(CounterCleanupService cleanupService, CleanupProperties cleanupProperties) {
        return registrar -> registrar.addTriggerTask(
                cleanupService::cleanup,
                new CronTrigger(cleanupProperties.cronExpression(), TimeZone.getTimeZone(cleanupProperties.timezone())));
    }
}
