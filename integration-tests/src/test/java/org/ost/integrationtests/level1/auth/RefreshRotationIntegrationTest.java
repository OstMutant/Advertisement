package org.ost.integrationtests.level1.auth;

import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.apikey.security.ApiKeyHasher;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.auth.server.config.AuthorizationServerBeans;
import org.ost.auth.server.repository.RefreshTokenUseRepository;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.token.RefreshTokenReuseGuard;
import org.ost.auth.server.token.ResourceAudienceTokenCustomizer;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.AuthServerScopes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AccessTokenAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContext;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.security.Principal;
import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies refresh-token rotation, reuse detection and the audience of renewed passes against real Postgres, driving the guard and Spring's own refresh provider. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class RefreshRotationIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final String SCOPE = AuthServerScopes.OWN_CONTENT;
    private static final String API = AuthServerTestFixtures.ISSUER + "/api";
    private static final String MCP = AuthServerTestFixtures.ISSUER + "/mcp";
    private static final String OLD_REFRESH_TOKEN = "old-refresh-token-value";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AuthServerProperties properties;
    private JdbcRegisteredClientRepository clients;
    private JdbcOAuth2AuthorizationService authorizations;
    private RefreshTokenReuseGuard guard;
    private RegisteredClient client;
    private OAuth2Authorization authorization;

    @BeforeEach
    void cleanDatabaseAndSeedAuthorization() {
        TestDataCleaner.cleanAll(jdbcClient);
        properties = AuthServerTestFixtures.properties();
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        clients = new JdbcRegisteredClientRepository(jdbcTemplate);
        authorizations = new JdbcOAuth2AuthorizationService(jdbcTemplate, clients);
        AuthorizationServerBeans beans = new AuthorizationServerBeans();
        OAuth2TokenGenerator<OAuth2Token> tokenGenerator = beans.tokenGenerator(beans.jwkSource(properties),
                new ResourceAudienceTokenCustomizer(new AllowedResources(properties)));
        guard = new RefreshTokenReuseGuard(new OAuth2RefreshTokenAuthenticationProvider(authorizations, tokenGenerator),
                authorizations, new RefreshTokenUseRepository(jdbcClient), new ApiKeyHasher(), new TransactionTemplate(transactionManager));
        client = seedClient("client-1");
        authorization = seedAuthorization(client, OLD_REFRESH_TOKEN, API);
    }

    @AfterEach
    void resetContext() {
        AuthorizationServerContextHolder.resetContext();
    }

    private RegisteredClient seedClient(String clientId) {
        RegisteredClient registered = new ClientSettingsPolicy(properties).apply(RegisteredClient.withId(clientId)
                .clientId(clientId)
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .scope(SCOPE)
                .build());
        clients.save(registered);
        return registered;
    }

    private OAuth2Authorization seedAuthorization(RegisteredClient owner, String refreshToken, String resource) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        OAuth2AuthorizationRequest request = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(AuthServerTestFixtures.ISSUER + "/oauth2/authorize")
                .clientId(owner.getClientId())
                .redirectUri("https://client.example.com/callback")
                .scopes(Set.of(SCOPE))
                .additionalParameters(Map.of("resource", resource))
                .build();
        OAuth2Authorization seeded = OAuth2Authorization.withRegisteredClient(owner)
                .principalName("subject-1")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(Set.of(SCOPE))
                .attribute(Principal.class.getName(), UsernamePasswordAuthenticationToken.authenticated("subject-1", null, List.of()))
                .attribute(OAuth2AuthorizationRequest.class.getName(), request)
                .token(new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "old-access-token", now, now.plus(15, ChronoUnit.MINUTES), Set.of(SCOPE)))
                .refreshToken(new OAuth2RefreshToken(refreshToken, now, now.plus(30, ChronoUnit.DAYS)))
                .build();
        authorizations.save(seeded);
        return seeded;
    }

    private Authentication refresh(RegisteredClient caller, String refreshToken, Map<String, Object> parameters) {
        AuthorizationServerContextHolder.setContext(new TestContext(properties.issuer()));
        try {
            Authentication clientPrincipal = new OAuth2ClientAuthenticationToken(caller, ClientAuthenticationMethod.NONE, null);
            return guard.authenticate(new OAuth2RefreshTokenAuthenticationToken(refreshToken, clientPrincipal, null, parameters));
        } finally {
            AuthorizationServerContextHolder.resetContext();
        }
    }

    private static OAuth2RefreshToken renewedRefreshToken(Authentication result) {
        return ((OAuth2AccessTokenAuthenticationToken) result).getRefreshToken();
    }

    @Test
    void refreshRotatesTheRefreshTokenAndTheOldOneNoLongerWorks() {
        OAuth2RefreshToken renewed = renewedRefreshToken(refresh(client, OLD_REFRESH_TOKEN, Map.of()));

        assertThat(renewed.getTokenValue()).isNotEqualTo(OLD_REFRESH_TOKEN);
        assertThat(authorizations.findByToken(renewed.getTokenValue(), OAuth2TokenType.REFRESH_TOKEN)).isNotNull();
        assertThat(authorizations.findByToken(OLD_REFRESH_TOKEN, OAuth2TokenType.REFRESH_TOKEN)).isNull();
        assertThatThrownBy(() -> refresh(client, OLD_REFRESH_TOKEN, Map.of()))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo("invalid_grant");
    }

    @Test
    void reuseOfTheOldTokenRevokesTheRenewedOneToo() {
        OAuth2RefreshToken renewed = renewedRefreshToken(refresh(client, OLD_REFRESH_TOKEN, Map.of()));

        assertThatThrownBy(() -> refresh(client, OLD_REFRESH_TOKEN, Map.of())).isInstanceOf(OAuth2AuthenticationException.class);

        assertThat(authorizations.findById(authorization.getId())).isNull();
        assertThat(authorizations.findByToken(renewed.getTokenValue(), OAuth2TokenType.REFRESH_TOKEN)).isNull();
    }

    @Test
    void twoParallelRefreshesWithOneTokenGiveOneSuccessAndARevokedGrant() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Optional<Throwable>> first = executor.submit(() -> attemptAfter(start));
            Future<Optional<Throwable>> second = executor.submit(() -> attemptAfter(start));
            start.countDown();
            List<Optional<Throwable>> outcomes = List.of(first.get(), second.get());

            assertThat(outcomes.stream().filter(Optional::isEmpty)).hasSize(1);
            assertThat(outcomes.stream().flatMap(Optional::stream))
                    .singleElement()
                    .isInstanceOf(OAuth2AuthenticationException.class);
        } finally {
            executor.shutdownNow();
        }

        assertThat(authorizations.findById(authorization.getId())).isNull();
    }

    private Optional<Throwable> attemptAfter(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            refresh(client, OLD_REFRESH_TOKEN, Map.of());
            return Optional.empty();
        } catch (OAuth2AuthenticationException e) {
            return Optional.of(e);
        }
    }

    @Test
    void refreshOfAnotherClientsTokenIsRefusedAndDoesNotUseTheTokenUp() {
        RegisteredClient other = seedClient("client-2");

        assertThatThrownBy(() -> refresh(other, OLD_REFRESH_TOKEN, Map.of())).isInstanceOf(OAuth2AuthenticationException.class);

        assertThat(authorizations.findById(authorization.getId())).isNotNull();
        assertThat(renewedRefreshToken(refresh(client, OLD_REFRESH_TOKEN, Map.of()))).isNotNull();
    }

    @Test
    void renewedPassKeepsTheAudienceOfTheOriginalGrant() throws ParseException {
        OAuth2AccessTokenAuthenticationToken result = (OAuth2AccessTokenAuthenticationToken) refresh(client, OLD_REFRESH_TOKEN, Map.of());

        assertThat(SignedJWT.parse(result.getAccessToken().getTokenValue()).getJWTClaimsSet().getAudience()).containsExactly(API);
    }

    @Test
    void refreshNamingTheOriginalResourceIsAccepted() throws ParseException {
        OAuth2AccessTokenAuthenticationToken result =
                (OAuth2AccessTokenAuthenticationToken) refresh(client, OLD_REFRESH_TOKEN, Map.of("resource", API));

        assertThat(SignedJWT.parse(result.getAccessToken().getTokenValue()).getJWTClaimsSet().getAudience()).containsExactly(API);
    }

    @Test
    void refreshNamingAnotherResourceIsRefusedAndDoesNotUseTheTokenUp() {
        assertThatThrownBy(() -> refresh(client, OLD_REFRESH_TOKEN, Map.of("resource", MCP)))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo("invalid_target");

        assertThat(renewedRefreshToken(refresh(client, OLD_REFRESH_TOKEN, Map.of()))).isNotNull();
    }

    /** An authorization server context at a fixed issuer, set around each call because the holder is per thread. */
    private record TestContext(String issuer) implements AuthorizationServerContext {

        @Override
        public String getIssuer() {
            return issuer;
        }

        @Override
        public AuthorizationServerSettings getAuthorizationServerSettings() {
            return AuthorizationServerSettings.builder().issuer(issuer).build();
        }
    }
}
