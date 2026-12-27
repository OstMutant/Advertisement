package org.ost.integrationtests.support;

import java.util.Map;
import java.util.Optional;
import lombok.NonNull;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.attachment.spi.AttachmentPort;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.ost.platform.user.spi.UserPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;

/** Shared Spring wiring for {@code *RepositoryTest} classes: an explicit auto-configuration allow-list, empty ComponentFactory beans for absent starters and the cheapest password hashing. */
@TestConfiguration
@RepositoryTestAutoConfig
@EnableJdbcAuditing
public class RepositoryTestSupport {

    // @ConditionalOnMissingBean: a test that supplies its own request-scoped AuditorAware (e.g. a Level 3 REST scenario) already provides this bean.
    @Bean
    @ConditionalOnMissingBean(AuditorAware.class)
    public MutableAuditorAware auditorAware() {
        return new MutableAuditorAware();
    }

    // @ConditionalOnMissingBean: a test that also includes the real AuditAutoConfiguration (e.g. a Level 3 REST scenario) already provides this bean.
    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<AuditPort> auditPortFactory(ObjectProvider<AuditPort> provider) {
        return new ComponentFactory<>(provider);
    }

    // @ConditionalOnMissingBean: a test that also includes the real AttachmentAutoConfiguration (e.g. a Level 3 REST scenario) already provides this bean.
    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<AttachmentPort> attachmentPortFactory(ObjectProvider<AttachmentPort> provider) {
        return new ComponentFactory<>(provider);
    }

    // @ConditionalOnMissingBean: AdvertisementRepositoryTest's own AdvertisementAutoConfiguration already provides this bean.
    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<AdvertisementPort> advertisementPortFactory(ObjectProvider<AdvertisementPort> provider) {
        return new ComponentFactory<>(provider);
    }

    // @ConditionalOnMissingBean: ProviderProfileRepositoryTest's own ProviderProfileAutoConfiguration already provides this bean.
    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<ProviderProfilePort> providerProfilePortFactory(ObjectProvider<ProviderProfilePort> provider) {
        return new ComponentFactory<>(provider);
    }

    // @ConditionalOnMissingBean: a test that also includes the real UserAutoConfiguration already provides this bean.
    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<UserPort> userPortFactory(ObjectProvider<UserPort> provider) {
        return new ComponentFactory<>(provider);
    }

    // Cheapest bcrypt strength, in tests only: every test user registered through the API gets faster.
    @Bean
    static BeanPostProcessor cheapPasswordHashing() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
                return "passwordEncoder".equals(beanName)
                        ? new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(4)))
                        : bean;
            }
        };
    }

    /** {@code @CreatedBy} needs the real id of a row that already exists (the FK target), so the
     *  auditor can't be a fixed constant — it's set per test after creating the fixture actor. */
    public static class MutableAuditorAware implements AuditorAware<Long> {
        private Long currentUserId;

        public void setCurrentUserId(@NonNull Long id) {
            this.currentUserId = id;
        }

        @Override
        public @org.jspecify.annotations.NonNull Optional<Long> getCurrentAuditor() {
            return Optional.ofNullable(currentUserId);
        }
    }
}
