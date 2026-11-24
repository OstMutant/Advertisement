package org.ost.auth.config;

import liquibase.integration.spring.SpringLiquibase;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.apikey.spi.ApiKeyPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

import javax.sql.DataSource;

/** Auto-configures the credential domain (API keys) -- its own Liquibase migration plus the {@code ApiKeyPort} component factory bean. */
@AutoConfiguration(afterName = "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration")
@ConditionalOnClass(DataSource.class)
@ComponentScan({"org.ost.auth.apikey.spi", "org.ost.auth.apikey.services", "org.ost.auth.apikey.repository", "org.ost.auth.apikey.security"})
@EnableJdbcRepositories(basePackages = "org.ost.auth.apikey.repository")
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
}
