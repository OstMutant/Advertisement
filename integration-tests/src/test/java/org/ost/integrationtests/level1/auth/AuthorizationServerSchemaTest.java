package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;

import javax.sql.DataSource;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the sign-in server tables hold what Spring's JDBC services write, including a client id that is a URL longer than Spring's default column width. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AuthorizationServerSchemaTest extends AbstractPostgresIntegrationTest {

    private static final String SCOPE = "marketplace.own";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    private JdbcRegisteredClientRepository clients;
    private JdbcOAuth2AuthorizationService authorizations;
    private JdbcOAuth2AuthorizationConsentService consents;

    @BeforeEach
    void cleanDatabaseAndCreateServices() {
        TestDataCleaner.cleanAll(jdbcClient);
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        clients = new JdbcRegisteredClientRepository(jdbcTemplate);
        authorizations = new JdbcOAuth2AuthorizationService(jdbcTemplate, clients);
        consents = new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, clients);
    }

    private static RegisteredClient clientWithUrlId() {
        String url = "https://client.example.com/" + "a".repeat(300) + "/client.json";
        return RegisteredClient.withId(url)
                .clientId(url)
                .clientName("Url client")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri("https://client.example.com/callback")
                .scope(SCOPE)
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
                .build();
    }

    @Test
    void registeredClientWithUrlIdIsSavedAndReadBack() {
        RegisteredClient client = clientWithUrlId();

        clients.save(client);

        RegisteredClient found = clients.findByClientId(client.getClientId());
        assertThat(found).isNotNull();
        assertThat(found.getId()).isEqualTo(client.getId());
        assertThat(found.getRedirectUris()).containsExactly("https://client.example.com/callback");
        assertThat(found.getScopes()).containsExactly(SCOPE);
        assertThat(found.getClientSettings().isRequireProofKey()).isTrue();
    }

    @Test
    void authorizationOfUrlClientIsSavedAndReadBack() {
        RegisteredClient client = clientWithUrlId();
        clients.save(client);
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "access-token-value", issuedAt, issuedAt.plus(15, ChronoUnit.MINUTES), Set.of(SCOPE));
        OAuth2Authorization authorization = OAuth2Authorization.withRegisteredClient(client)
                .principalName("subject-1")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(Set.of(SCOPE))
                .token(accessToken)
                .build();

        authorizations.save(authorization);

        OAuth2Authorization found = authorizations.findById(authorization.getId());
        assertThat(found).isNotNull();
        assertThat(found.getRegisteredClientId()).isEqualTo(client.getId());
        assertThat(found.getPrincipalName()).isEqualTo("subject-1");
        assertThat(found.getAuthorizedScopes()).containsExactly(SCOPE);
        assertThat(found.getAccessToken().getToken().getTokenValue()).isEqualTo("access-token-value");
        assertThat(found.getAccessToken().getToken().getExpiresAt()).isEqualTo(issuedAt.plus(15, ChronoUnit.MINUTES));
        assertThat(authorizations.findByToken("access-token-value", null)).isNotNull();
    }

    @Test
    void consentOfUrlClientIsSavedReadBackAndRemoved() {
        RegisteredClient client = clientWithUrlId();
        clients.save(client);
        OAuth2AuthorizationConsent consent = OAuth2AuthorizationConsent.withId(client.getId(), "subject-1")
                .scope(SCOPE)
                .build();

        consents.save(consent);

        OAuth2AuthorizationConsent found = consents.findById(client.getId(), "subject-1");
        assertThat(found).isNotNull();
        assertThat(found.getScopes()).containsExactly(SCOPE);

        consents.remove(found);

        assertThat(consents.findById(client.getId(), "subject-1")).isNull();
    }

    @Test
    void refreshTokenUseIsClaimedOnlyOnce() {
        String claim = "INSERT INTO oauth2_refresh_token_use(token_hash, authorization_id) VALUES (:hash, :authorizationId) ON CONFLICT DO NOTHING";
        String hash = "a".repeat(64);

        int first = jdbcClient.sql(claim).param("hash", hash).param("authorizationId", "authorization-1").update();
        int second = jdbcClient.sql(claim).param("hash", hash).param("authorizationId", "authorization-1").update();

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();
    }
}
