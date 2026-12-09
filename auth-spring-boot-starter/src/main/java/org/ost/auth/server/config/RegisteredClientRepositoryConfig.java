package org.ost.auth.server.config;

import org.ost.auth.server.cimd.CimdAddressPolicy;
import org.ost.auth.server.cimd.CimdClientResolver;
import org.ost.auth.server.cimd.CimdDocumentFetcher;
import org.ost.auth.server.cimd.CimdProperties;
import org.ost.auth.server.cimd.CimdRegisteredClientRepository;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.platform.core.FailureRateLimiter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

/** The one home of the {@link RegisteredClientRepository} bean of the sign-in server and of the client metadata document lookup behind it. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnAuthorizationServer
@EnableConfigurationProperties(CimdProperties.class)
public class RegisteredClientRepositoryConfig {

    private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(3);

    @Bean
    public CimdDocumentFetcher cimdDocumentFetcher(CimdProperties properties) {
        return new CimdDocumentFetcher(new CimdAddressPolicy(properties.allowLoopback()), FETCH_TIMEOUT);
    }

    @Bean
    public CimdClientResolver cimdClientResolver(CimdDocumentFetcher fetcher, ClientSettingsPolicy policy, CimdProperties properties) {
        return new CimdClientResolver(fetcher, policy, properties.allowLoopback());
    }

    @Bean
    public RegisteredClientRepository registeredClientRepository(JdbcOperations jdbcOperations, CimdClientResolver resolver,
                                                                 AuthLimitProperties limits) {
        return new CimdRegisteredClientRepository(new JdbcRegisteredClientRepository(jdbcOperations), resolver,
                new FailureRateLimiter(limits.urlClientFetchesPerMinute(), Duration.ofMinutes(1)),
                RegisteredClientRepositoryConfig::callerAddress);
    }

    // The remote address of the request being handled; only a request looks a client up by its URL id.
    private static String callerAddress() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest().getRemoteAddr();
    }
}
