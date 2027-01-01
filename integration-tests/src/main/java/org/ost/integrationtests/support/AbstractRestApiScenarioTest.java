package org.ost.integrationtests.support;

import jakarta.servlet.Filter;
import lombok.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.ost.attachment.services.StorageService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.platform.user.model.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.HandlerMapping;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.Base64;
import java.util.Collection;
import java.util.function.Supplier;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Shared Level 3 scaffolding: DB cleanup and a real security-chain MockMvc before each test, S3 stubs, and helpers that register users and issue their keys. */
public abstract class AbstractRestApiScenarioTest extends AbstractPostgresIntegrationTest {

    @MockitoBean protected S3Client s3Client;
    @MockitoBean protected StorageService storageService;

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JdbcClient jdbcClient;
    @Autowired @Qualifier("springSecurityFilterChain") private Filter springSecurityFilterChain;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUpRestApiScenario() {
        boolean countsAsCoverage = getClass().isAnnotationPresent(Level3ScenarioTest.class);
        ExercisedOperations.recordScenarioClass(getClass());
        TestDataCleaner.cleanAll(jdbcClient);
        // A request counts only when it reached a handler; a security rejection does not exercise an operation.
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).addFilters(springSecurityFilterChain)
                .alwaysDo(result -> {
                    Object pattern = result.getRequest().getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                    if (countsAsCoverage && pattern != null) {
                        ExercisedOperations.recordRequest(result.getRequest().getMethod(), pattern.toString(), result.getResponse().getStatus());
                    }
                }).build();
    }

    /** Test user together with the raw bearer key issued for it, which tests send in the Authorization header. */
    protected record RegisteredUser(long id, String email, String password, String rawApiKey) {
    }

    /** Registers a plain user through the API (registration never creates an administrator) and issues its bearer key. */
    protected RegisteredUser registerUserAndIssueApiKey(String namePrefix) throws Exception {
        return registerAndIssueApiKey(namePrefix, Role.USER);
    }

    /** Registers a user through the API, makes it an administrator with one update, and issues its bearer key. */
    protected RegisteredUser registerAdministratorAndIssueApiKey(String namePrefix) throws Exception {
        return registerAndIssueApiKey(namePrefix, Role.ADMIN);
    }

    /** Registers a user through the API, sets its role with one update when it is not USER, and issues its bearer key. */
    protected RegisteredUser registerAndIssueApiKey(@NonNull String namePrefix, @NonNull Role role) throws Exception {
        String email = namePrefix.toLowerCase().replace(" ", "") + "-" + System.nanoTime() + "@example.com";
        String password = "password123";
        String registerBody = """
                {"name":"%s","email":"%s","password":"%s"}""".formatted(namePrefix, email, password);
        String registerResponse = mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(registerBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long userId = JsonScenarioUtils.extractId(registerResponse);
        if (role != Role.USER) {
            jdbcClient.sql("UPDATE user_information SET role = :role WHERE id = :id").param("role", role.name()).param("id", userId).update();
        }

        String basicAuth = Base64.getEncoder().encodeToString((email + ":" + password).getBytes());
        String apiKeyResponse = mockMvc.perform(post("/api/api-keys").header(HttpHeaders.AUTHORIZATION, "Basic " + basicAuth))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String rawKey = JsonScenarioUtils.extractStringField(apiKeyResponse, "rawKey");
        return new RegisteredUser(userId, email, password, rawKey);
    }

    protected long createCategory(RegisteredUser admin, String name) throws Exception {
        return createTaxon(admin, "CATEGORY", name);
    }

    protected long createCity(RegisteredUser admin, String name) throws Exception {
        return createTaxon(admin, "CITY", name);
    }

    /** Creates a taxon of the given type with one name as the administrator and returns its id. */
    protected long createTaxon(RegisteredUser admin, String type, String name) throws Exception {
        String response = mockMvc.perform(post("/api/taxons")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"type":"%s","translations":[{"locale":"en","name":"%s","description":"%s"},{"locale":"uk","name":"%s","description":"%s"}]}"""
                                .formatted(type, name, name, name, name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonScenarioUtils.extractId(response);
    }

    /** Posts one provider profile from the body as the owner, expects it created and returns the response body. */
    protected String postProviderProfile(RegisteredUser owner, String body) throws Exception {
        return mockMvc.perform(post("/api/provider-profiles")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    /** Creates one provider profile from the body as the owner and returns its id. */
    protected long createProviderProfile(RegisteredUser owner, String body) throws Exception {
        return JsonScenarioUtils.extractId(postProviderProfile(owner, body));
    }

    protected static String bearer(RegisteredUser user) {
        return "Bearer " + user.rawApiKey();
    }

    /** Runs the action with the user signed in as on the site, then clears the security context. */
    protected <T> T callAs(long userId, Collection<? extends GrantedAuthority> authorities, Supplier<T> action) {
        SecurityContextHolder.getContext().setAuthentication(new PreAuthenticatedAuthenticationToken(userId, null, authorities));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** Runs the action with the user signed in as on the site, then clears the security context. */
    protected void runAs(long userId, Collection<? extends GrantedAuthority> authorities, Runnable action) {
        callAs(userId, authorities, () -> {
            action.run();
            return null;
        });
    }
}
