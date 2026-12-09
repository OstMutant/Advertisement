package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.auth.server.services.SignInClientService;
import org.ost.auth.server.spi.SignInClientPortImpl;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.auth.dto.SignInClientDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/** Verifies against real Postgres that the port names where one pending authorization sends the access, and describes nothing for a state that is not this client's and this person's. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class SignInClientPortImplTest extends AbstractPostgresIntegrationTest {

    private static final String PERSON = "subject-1";
    private static final String TRUSTED = "https://assistant.example.org/callback";
    private static final String OTHER = "https://evil.example.net/callback";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    private JdbcRegisteredClientRepository stored;
    private JdbcOAuth2AuthorizationService authorizations;
    private SignInClientPortImpl port;

    @BeforeEach
    void cleanDatabaseAndCreatePort() {
        TestDataCleaner.cleanAll(jdbcClient);
        stored = new JdbcRegisteredClientRepository(new JdbcTemplate(dataSource));
        authorizations = new JdbcOAuth2AuthorizationService(new JdbcTemplate(dataSource), stored);
        port = new SignInClientPortImpl(new SignInClientService(stored, authorizations));
    }

    @Test
    void twoHostClientIsShownWithTheHostOfThisAuthorizationWhicheverItIs() {
        RegisteredClient client = register("two-hosts", TRUSTED, OTHER);
        pending(client, "to-trusted", TRUSTED);
        pending(client, "to-other", OTHER);

        assertThat(port.describe("two-hosts", "to-trusted", PERSON))
                .contains(new SignInClientDto("Chat assistant", "assistant.example.org", null, null));
        assertThat(port.describe("two-hosts", "to-other", PERSON))
                .contains(new SignInClientDto("Chat assistant", "evil.example.net", null, null));
    }

    @Test
    void urlClientIsShownWithTheTargetHostAndTheHostOfItsId() {
        String id = "https://client.example.com/metadata.json";
        pending(register(id, OTHER), "s", OTHER);

        assertThat(port.describe(id, "s", PERSON))
                .contains(new SignInClientDto("Chat assistant", "evil.example.net", "client.example.com", null));
    }

    @Test
    void appAddressIsShownByItsSchemeEvenWhenItNamesAHost() {
        List<String> addresses = List.of("com.example.app:/callback", "otherapp://assistant.example.org/callback");
        RegisteredClient client = register("native", addresses.toArray(String[]::new));
        pending(client, "no-host", addresses.getFirst());
        pending(client, "with-host", addresses.getLast());

        assertThat(port.describe("native", "no-host", PERSON).orElseThrow().redirectTarget()).isEqualTo("com.example.app:");
        assertThat(port.describe("native", "with-host", PERSON).orElseThrow().redirectTarget()).isEqualTo("otherapp:");
    }

    @Test
    void requestWithoutARedirectAddressUsesTheOnlyRegisteredOne() {
        pending(register("one", TRUSTED), "s", null);

        assertThat(port.describe("one", "s", PERSON).orElseThrow().redirectTarget()).isEqualTo("assistant.example.org");
    }

    @Test
    void requestWithoutARedirectAddressIsEmptyForSeveralRegisteredOnes() {
        pending(register("two", TRUSTED, OTHER), "s", null);

        assertThat(port.describe("two", "s", PERSON)).isEmpty();
    }

    @Test
    void unknownStateIsEmpty() {
        pending(register("plain", TRUSTED), "s", TRUSTED);

        assertThat(port.describe("plain", "another", PERSON)).isEmpty();
    }

    @Test
    void stateOfAnotherClientIsEmpty() {
        register("shown", TRUSTED);
        pending(register("asking", OTHER), "s", OTHER);

        assertThat(port.describe("shown", "s", PERSON)).isEmpty();
    }

    @Test
    void stateOfAnotherPersonIsEmpty() {
        pending(register("plain", TRUSTED), "s", TRUSTED);

        assertThat(port.describe("plain", "s", "subject-2")).isEmpty();
    }

    @Test
    void clientIsNeverLookedUpByTheIdOfTheAddressSoThePageFetchesNothing() {
        JdbcRegisteredClientRepository watched = spy(stored);
        SignInClientPortImpl watchedPort = new SignInClientPortImpl(new SignInClientService(watched, authorizations));
        pending(register("plain", TRUSTED), "s", TRUSTED);

        assertThat(watchedPort.describe("plain", "s", PERSON)).isPresent();
        assertThat(watchedPort.describe("https://client.example.com/other.json", "another", PERSON)).isEmpty();

        verify(watched, never()).findByClientId(any());
    }

    @Test
    void unknownClientIsEmpty() {
        assertThat(port.describe("nobody", "s", PERSON)).isEmpty();
    }

    @Test
    void languagesOfTheSignInRequestAreReadBackFromThePendingAuthorization() {
        RegisteredClient client = register("asks-ukrainian", TRUSTED);
        pending(client, "uk-state", TRUSTED, Map.of("ui_locales", "uk en"));

        assertThat(port.describe("asks-ukrainian", "uk-state", PERSON)).map(SignInClientDto::uiLocales).contains("uk en");
    }

    private RegisteredClient register(String clientId, String... redirectUris) {
        stored.save(RegisteredClient.withId(clientId)
                .clientId(clientId)
                .clientName("Chat assistant")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUris(uris -> uris.addAll(List.of(redirectUris)))
                .build());
        return stored.findByClientId(clientId);
    }

    private void pending(RegisteredClient client, String state, String requestedRedirectUri) {
        pending(client, state, requestedRedirectUri, Map.of());
    }

    private void pending(RegisteredClient client, String state, String requestedRedirectUri, Map<String, Object> additionalParameters) {
        authorizations.save(OAuth2Authorization.withRegisteredClient(client)
                .principalName(PERSON)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .attribute(OAuth2AuthorizationRequest.class.getName(), OAuth2AuthorizationRequest.authorizationCode()
                        .authorizationUri("https://issuer.example.com/oauth2/authorize")
                        .clientId(client.getClientId())
                        .redirectUri(requestedRedirectUri)
                        .additionalParameters(additionalParameters)
                        .build())
                .attribute(OAuth2ParameterNames.STATE, state)
                .build());
    }
}
