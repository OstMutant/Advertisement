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
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the port describes stored clients as a name and a host against real Postgres: a plain client by redirect host, a URL client by client id host, an unknown id as empty. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class SignInClientPortImplTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    private JdbcRegisteredClientRepository stored;
    private SignInClientPortImpl port;

    @BeforeEach
    void cleanDatabaseAndCreatePort() {
        TestDataCleaner.cleanAll(jdbcClient);
        stored = new JdbcRegisteredClientRepository(new JdbcTemplate(dataSource));
        port = new SignInClientPortImpl(new SignInClientService(stored));
    }

    @Test
    void plainClientIsDescribedByNameAndRedirectHost() {
        stored.save(client("plain-1", "Chat assistant", "https://assistant.example.org/callback"));

        assertThat(port.describe("plain-1")).contains(new SignInClientDto("Chat assistant", "assistant.example.org"));
    }

    @Test
    void urlClientIsDescribedByNameAndClientIdHost() {
        String id = "https://client.example.com/metadata.json";
        stored.save(client(id, "Docs client", "https://other.example.net/callback"));

        assertThat(port.describe(id)).contains(new SignInClientDto("Docs client", "client.example.com"));
    }

    @Test
    void unknownClientIsEmpty() {
        assertThat(port.describe("nobody")).isEmpty();
    }

    private static RegisteredClient client(String clientId, String name, String redirectUri) {
        return RegisteredClient.withId(clientId)
                .clientId(clientId)
                .clientName(name)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(redirectUri)
                .build();
    }
}
