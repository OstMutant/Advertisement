package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.BeforeEach;
import org.ost.contact.config.ContactAutoConfiguration;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.orchestrator.config.OrchestratorAutoConfiguration;
import org.ost.orchestrator.services.ProviderProfileSaveService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
import org.ost.orchestrator.spi.CurrentUserHook;
import org.ost.orchestrator.spi.SessionActorHook;
import org.ost.orchestrator.spi.SettingsChangeHook;
import org.ost.orchestrator.spi.UiLabelHook;
import org.ost.orchestrator.spi.UiLocaleHook;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.promotion.config.PromotionAutoConfiguration;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.ost.provider.repository.ProviderProfileRepository;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

/** Level 2 base for the all-or-nothing delete tests: the orchestrator over the user, taxon, provider profile, contact, feedback and promotion starters, the shell's hooks mocked, and an empty database before every test. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        TaxonAutoConfiguration.class,
        ProviderProfileAutoConfiguration.class,
        ContactAutoConfiguration.class,
        FeedbackAutoConfiguration.class,
        PromotionAutoConfiguration.class,
        OrchestratorAutoConfiguration.class,
        RepositoryTestSupport.class
})
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=2", "app.public-base-url=http://localhost:8080"})
abstract class AbstractOrchestratorTransactionTest extends AbstractPostgresIntegrationTest {

    // The application shell implements these hooks in production; AuditPort is mocked so a test can make its call fail.
    @MockitoBean protected AuditPort auditPort;
    @MockitoBean private UiLabelHook uiLabelHook;
    @MockitoBean private UiLocaleHook uiLocaleHook;
    @MockitoBean private CredentialScopeHook credentialScopeHook;
    @MockitoBean private CurrentUserHook currentUserHook;
    @MockitoBean private CurrentUserChangeHook currentUserChangeHook;
    @MockitoBean private SessionActorHook sessionActorHook;
    @MockitoBean private SettingsChangeHook settingsChangeHook;

    @Autowired protected ProviderProfileSaveService providerProfileSaveService;
    @Autowired protected ProviderProfileRepository providerProfileRepository;
    @Autowired protected UserRepository userRepository;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    protected Long newUser(String name) {
        return UserTestFixtures.createTestUser(userRepository, name, name.toLowerCase() + "-" + UUID.randomUUID() + "@example.com").getId();
    }
}
