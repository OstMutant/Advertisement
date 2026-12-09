package org.ost.auth.config;

import liquibase.integration.spring.SpringLiquibase;
import org.ost.auth.server.config.AuthorizationServerBeans;
import org.ost.auth.server.config.AuthorizationServerCleanupConfig;
import org.ost.auth.server.config.AuthorizationServerConfig;
import org.ost.auth.server.config.RegisteredClientRepositoryConfig;
import org.ost.auth.server.config.SignInClientConfig;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.apikey.spi.ApiKeyPort;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

import javax.sql.DataSource;

/** Auto-configures the credential domain (API keys and the sign-in server) -- its own Liquibase migration, the {@code ApiKeyPort} component factory bean and the sign-in server when {@code marketplace.auth.server.enabled} is true. */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@ComponentScan({"org.ost.auth.apikey.spi", "org.ost.auth.apikey.services", "org.ost.auth.apikey.repository", "org.ost.auth.apikey.security"})
@EnableJdbcRepositories(basePackages = "org.ost.auth.apikey.repository")
@Import({RegisteredClientRepositoryConfig.class, AuthorizationServerBeans.class, AuthorizationServerConfig.class, AuthorizationServerCleanupConfig.class, SignInClientConfig.class})
public class AuthAutoConfiguration {

    @Bean("authLiquibase")
    @ConditionalOnMissingBean(name = "authLiquibase")
    public SpringLiquibase authLiquibase(DataSource dataSource) {
        SpringLiquibase liq = new SpringLiquibase();
        liq.setDataSource(dataSource);
        liq.setChangeLog("classpath:db/auth-changelog/auth-changelog-master.xml");
        return liq;
    }

    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<ApiKeyPort> apiKeyPortFactory(ObjectProvider<ApiKeyPort> p) {
        return new ComponentFactory<>(p);
    }

    @Bean
    @ConditionalOnMissingBean
    public ComponentFactory<CounterPort> counterPortFactory(ObjectProvider<CounterPort> p) {
        return new ComponentFactory<>(p);
    }
}
