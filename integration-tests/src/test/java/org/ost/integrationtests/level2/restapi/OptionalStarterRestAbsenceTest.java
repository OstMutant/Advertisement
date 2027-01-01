package org.ost.integrationtests.level2.restapi;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.RepositoryTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Level 2: with each optional starter left out every REST operation answers without a server fault or a refusal of the signed-in administrator, the operations that need it answer 503 and the saves and deletes of the main entities run to the end; review and reply changes, history restores and a gallery delete, which look their target up first, answer 503 too; without the taxon starter a category or city filter answers 503 and an unfiltered list still works. */
class OptionalStarterRestAbsenceTest extends AbstractPostgresIntegrationTest {

    /** One optional starter: its name (the test's display name), its base package, and the operations and life-cycle steps that must answer 503 without it. */
    private record Starter(String name, String basePackage, List<String> unavailableOperations, List<String> unavailableSteps) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** The header values of one registered administrator; {@code bearer} is null when the auth starter is left out, as no key can be issued then. */
    private record Credentials(String basic, String bearer) {
        String header() {
            return bearer != null ? bearer : basic;
        }
    }

    /** What the sweep of all operations and the life cycles of the main entities answered. */
    private record Sweep(Map<String, String> statuses, Map<String, String> lifecycle) {
    }

    private static final String KEY_ISSUE = "POST /api/api-keys";
    private static final String UNKNOWN_ID = "999999";
    private static final String ADVERTISEMENT = """
            {"title":"Sweep ad","description":"Description","adKind":"OFFER"}""";
    private static final String PROFILE = """
            {"kind":"MASTER","about":"Plumber"}""";
    private static final String VIDEO = """
            {"url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ"}""";
    private static final String CATEGORY = """
            {"type":"CATEGORY","translations":[{"locale":"en","name":"Sweep","description":"Sweep"},{"locale":"uk","name":"Обхід","description":"Обхід"}]}""";
    private static final String CATEGORY_CHANGE = """
            {"translations":[{"locale":"en","name":"Swept","description":"Swept"},{"locale":"uk","name":"Обійдено","description":"Обійдено"}]}""";
    private static final String REVIEW = """
            {"rating":5,"text":"Good"}""";
    private static final String REPLY = """
            {"text":"Thanks"}""";
    private static final String REPORT = """
            {"reason":"Spam"}""";

    static Stream<Starter> optionalStarters() {
        return Stream.of(
                new Starter("audit", "org.ost.audit.", List.of(), List.of()),
                new Starter("attachment", "org.ost.attachment.", List.of(), List.of("advertisement video")),
                new Starter("advertisement", "org.ost.advertisement.", List.of(),
                        List.of("advertisement create", "advertisement change", "advertisement video", "advertisement delete")),
                new Starter("provider-profile", "org.ost.provider.", List.of(),
                        List.of("profile create", "profile change", "profile delete")),
                new Starter("auth", "org.ost.auth.", List.of(KEY_ISSUE), List.of()),
                new Starter("contact", "org.ost.contact.", List.of(), List.of()),
                new Starter("counter", "org.ost.counter.", List.of(), List.of()),
                new Starter("feedback", "org.ost.feedback.", List.of(
                        "POST /api/moderation/feedback/{id}/approve", "POST /api/moderation/feedback/{id}/confirm-violation",
                        "POST /api/moderation/replies/{id}/approve", "POST /api/moderation/replies/{id}/confirm-violation"), List.of()),
                new Starter("promotion", "org.ost.promotion.", List.of(), List.of()),
                new Starter("taxon", "org.ost.taxon.", List.of(),
                        List.of("category create", "category change", "category delete")));
    }

    @Test
    void everyOperationAnswersWithEveryStarterPresent() {
        Sweep sweep = callAllOperations(null);

        assertThat(faults(sweep.statuses(), true)).isEmpty();
        assertThat(unexpectedSteps(sweep.lifecycle(), List.of())).isEmpty();
    }

    @ParameterizedTest(name = "every operation answers without the {0} starter")
    @MethodSource("optionalStarters")
    void everyOperationAnswersWithoutOneOptionalStarter(Starter starter) {
        Sweep sweep = callAllOperations(starter.basePackage());

        assertThat(faults(sweep.statuses(), keysCanBeIssued(starter.basePackage()))).isEmpty();
        assertThat(starter.unavailableOperations()).allSatisfy(operation -> assertThat(sweep.statuses()).containsEntry(operation, "503"));
        assertThat(unexpectedSteps(sweep.lifecycle(), starter.unavailableSteps())).isEmpty();
    }

    @Test
    void withoutTheTaxonStarterACategoryOrCityFilterAnswers503AndAnUnfilteredListStillWorksWithoutNamingTheTaxonTable() {
        runner("org.ost.taxon.").run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            JdbcClient jdbcClient = context.getBean(JdbcClient.class);
            TestDataCleaner.cleanAll(jdbcClient);
            MockMvc mvc = mvcOf(context);
            String authorization = registerAdministrator(mvc, jdbcClient, true).header();
            // A statement that names the table fails while it is renamed, so a filter that still reached it would end in an exception.
            jdbcClient.sql("ALTER TABLE taxon_assignment RENAME TO taxon_assignment_hidden").update();
            try {
                var created = mvc.perform(request(HttpMethod.POST, "/api/advertisements").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Unfiltered ad\",\"description\":\"Description\",\"adKind\":\"OFFER\"}")).andReturn().getResponse();
                assertThat(created.getStatus()).isEqualTo(201);

                var filteredAdvertisements = mvc.perform(request(HttpMethod.GET, "/api/advertisements?categoryIds=999999&cityTaxonId=999999")
                        .header(HttpHeaders.AUTHORIZATION, authorization)).andReturn().getResponse();
                assertThat(filteredAdvertisements.getStatus()).isEqualTo(503);

                var cityOnlyAdvertisements = mvc.perform(request(HttpMethod.GET, "/api/advertisements?cityTaxonId=999999")
                        .header(HttpHeaders.AUTHORIZATION, authorization)).andReturn().getResponse();
                assertThat(cityOnlyAdvertisements.getStatus()).isEqualTo(503);

                var filteredProfiles = mvc.perform(request(HttpMethod.GET, "/api/provider-profiles?categoryIds=999999&cityTaxonId=999999")
                        .header(HttpHeaders.AUTHORIZATION, authorization)).andReturn().getResponse();
                assertThat(filteredProfiles.getStatus()).isEqualTo(503);

                var advertisements = mvc.perform(request(HttpMethod.GET, "/api/advertisements")
                        .header(HttpHeaders.AUTHORIZATION, authorization)).andReturn().getResponse();
                assertThat(advertisements.getStatus()).isEqualTo(200);
                assertThat(advertisements.getContentAsString()).contains("Unfiltered ad");

                var profiles = mvc.perform(request(HttpMethod.GET, "/api/provider-profiles")
                        .header(HttpHeaders.AUTHORIZATION, authorization)).andReturn().getResponse();
                assertThat(profiles.getStatus()).isEqualTo(200);
            } finally {
                jdbcClient.sql("ALTER TABLE taxon_assignment_hidden RENAME TO taxon_assignment").update();
            }
        });
    }

    @Test
    void withoutTheTaxonStarterDeletingOrRestoringATaxonAnswers503() {
        runner("org.ost.taxon.").run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            TestDataCleaner.cleanAll(context.getBean(JdbcClient.class));
            MockMvc mvc = mvcOf(context);
            String authorization = registerAdministrator(mvc, context.getBean(JdbcClient.class), true).header();

            var deleted = mvc.perform(request(HttpMethod.DELETE, "/api/taxons/999999").header(HttpHeaders.AUTHORIZATION, authorization)
                    .header(HttpHeaders.IF_MATCH, "\"0\"")).andReturn().getResponse();
            var restored = mvc.perform(request(HttpMethod.POST, "/api/taxons/999999/restore").header(HttpHeaders.AUTHORIZATION, authorization))
                    .andReturn().getResponse();

            assertThat(deleted.getStatus()).isEqualTo(503);
            assertThat(restored.getStatus()).isEqualTo(503);
        });
    }

    @Test
    void withoutTheFeedbackStarterChangingAReviewOrAReplyAnswers503() {
        runner("org.ost.feedback.").run(context -> {
            TestDataCleaner.cleanAll(context.getBean(JdbcClient.class));
            MockMvc mvc = mvcOf(context);
            String bearer = registerAdministrator(mvc, context.getBean(JdbcClient.class), true).header();
            String review = "/api/feedback/" + UNKNOWN_ID;
            Map<String, String> answers = new LinkedHashMap<>();

            send(mvc, answers, "review change", json(HttpMethod.PUT, review, REVIEW).header(HttpHeaders.IF_MATCH, "\"0\""), bearer);
            send(mvc, answers, "reply create", json(HttpMethod.POST, review + "/reply", REPLY), bearer);
            send(mvc, answers, "reply change", json(HttpMethod.PUT, review + "/reply", REPLY).header(HttpHeaders.IF_MATCH, "\"0\""), bearer);
            send(mvc, answers, "reply delete", request(HttpMethod.DELETE, review + "/reply"), bearer);
            send(mvc, answers, "reply report", json(HttpMethod.POST, review + "/reply/flags", REPORT), bearer);

            assertThat(answers).allSatisfy((step, status) -> assertThat(status).as(step).isEqualTo("503"));
        });
    }

    @Test
    void withoutTheAuditStarterRestoringFromHistoryAnswers503() {
        runner("org.ost.audit.").run(context -> {
            TestDataCleaner.cleanAll(context.getBean(JdbcClient.class));
            MockMvc mvc = mvcOf(context);
            String bearer = registerAdministrator(mvc, context.getBean(JdbcClient.class), true).header();
            Map<String, String> answers = new LinkedHashMap<>();

            for (String history : List.of("advertisements/" + UNKNOWN_ID, "provider-profiles/" + UNKNOWN_ID, "users/" + UNKNOWN_ID,
                    "users/me/settings", "taxons/" + UNKNOWN_ID)) {
                send(mvc, answers, history, request(HttpMethod.POST, "/api/" + history + "/history/" + UNKNOWN_ID + "/restore")
                        .header(HttpHeaders.IF_MATCH, "\"0\""), bearer);
            }

            assertThat(answers).allSatisfy((step, status) -> assertThat(status).as(step).isEqualTo("503"));
        });
    }

    @Test
    void withoutTheAttachmentStarterDeletingAGalleryItemAnswers503() {
        runner("org.ost.attachment.").run(context -> {
            TestDataCleaner.cleanAll(context.getBean(JdbcClient.class));
            MockMvc mvc = mvcOf(context);
            String bearer = registerAdministrator(mvc, context.getBean(JdbcClient.class), true).header();
            Map<String, String> answers = new LinkedHashMap<>();
            String advertisement = idOf(send(mvc, answers, "advertisement create", json(HttpMethod.POST, "/api/advertisements", ADVERTISEMENT), bearer));

            send(mvc, answers, "media delete", request(HttpMethod.DELETE, "/api/advertisements/" + advertisement + "/media/" + UNKNOWN_ID), bearer);

            assertThat(answers).containsEntry("advertisement create", "201").containsEntry("media delete", "503");
        });
    }

    private static MockMvc mvcOf(WebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    /** A fault is a 5xx other than 503, a request that ended in an unhandled exception, a context that did not start, or a refusal of a signed-in caller. */
    private static List<String> faults(Map<String, String> statuses, boolean signedIn) {
        return statuses.entrySet().stream()
                .filter(e -> (e.getValue().startsWith("5") && !e.getValue().equals("503")) || e.getValue().startsWith("EXC") || e.getKey().equals("CONTEXT")
                        || (signedIn && (e.getValue().equals("401") || e.getValue().equals("403"))))
                .map(e -> e.getKey() + " -> " + e.getValue())
                .toList();
    }

    /** The life-cycle steps that did not answer 2xx, or 503 where the starter lists them. */
    private static List<String> unexpectedSteps(Map<String, String> lifecycle, List<String> unavailableSteps) {
        return lifecycle.entrySet().stream()
                .filter(e -> unavailableSteps.contains(e.getKey()) ? !e.getValue().equals("503") : !e.getValue().startsWith("2"))
                .map(e -> e.getKey() + " -> " + e.getValue())
                .toList();
    }

    private static boolean keysCanBeIssued(String hiddenPackage) {
        return !"org.ost.auth.".equals(hiddenPackage);
    }

    private Sweep callAllOperations(String hiddenPackage) {
        Map<String, String> statuses = new TreeMap<>();
        Map<String, String> lifecycle = new LinkedHashMap<>();
        runner(hiddenPackage).run(context -> {
            if (context.getStartupFailure() != null) {
                statuses.put("CONTEXT", String.valueOf(context.getStartupFailure().getMessage()));
                return;
            }
            JdbcClient jdbcClient = context.getBean(JdbcClient.class);
            TestDataCleaner.cleanAll(jdbcClient);
            MockMvc mvc = mvcOf(context);
            Credentials administrator = registerAdministrator(mvc, jdbcClient, keysCanBeIssued(hiddenPackage));
            if (administrator.bearer() != null) {
                runLifecycles(mvc, jdbcClient, administrator.bearer(), lifecycle);
            }
            for (String[] operation : operations(context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class))) {
                // Every path variable is an id that does not exist, so no call changes the data the next one needs.
                String url = operation[1].replaceAll("\\{[^}]+}", UNKNOWN_ID);
                String name = operation[0] + " " + operation[1];
                try {
                    // Key issuance takes the password only.
                    var builder = request(HttpMethod.valueOf(operation[0]), url)
                            .header(HttpHeaders.AUTHORIZATION, name.equals(KEY_ISSUE) ? administrator.basic() : administrator.header());
                    if (!operation[0].equals("GET") && !operation[0].equals("DELETE")) {
                        builder = builder.contentType(MediaType.APPLICATION_JSON).content("{}");
                    }
                    statuses.put(name, String.valueOf(mvc.perform(builder).andReturn().getResponse().getStatus()));
                } catch (Exception e) {
                    statuses.put(name, "EXC " + rootOf(e).getClass().getSimpleName());
                }
            }
        });
        return new Sweep(statuses, lifecycle);
    }

    /** Creates, changes and deletes one of each main entity, so the saves and deletes that call several modules run to the end. */
    private static void runLifecycles(MockMvc mvc, JdbcClient jdbcClient, String bearer, Map<String, String> steps) throws Exception {
        String advertisement = idOf(send(mvc, steps, "advertisement create", json(HttpMethod.POST, "/api/advertisements", ADVERTISEMENT), bearer));
        String advertisementUrl = "/api/advertisements/" + advertisement;
        send(mvc, steps, "advertisement change", json(HttpMethod.PUT, advertisementUrl, ADVERTISEMENT)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "advertisement", advertisement)), bearer);
        send(mvc, steps, "advertisement video", json(HttpMethod.POST, advertisementUrl + "/media/videos", VIDEO), bearer);
        send(mvc, steps, "advertisement delete", request(HttpMethod.DELETE, advertisementUrl)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "advertisement", advertisement)), bearer);

        String profile = idOf(send(mvc, steps, "profile create", json(HttpMethod.POST, "/api/provider-profiles", PROFILE), bearer));
        send(mvc, steps, "profile change", json(HttpMethod.PUT, "/api/provider-profiles/" + profile, PROFILE)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "provider_profile", profile)), bearer);
        send(mvc, steps, "profile delete", request(HttpMethod.DELETE, "/api/provider-profiles/" + profile)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "provider_profile", profile)), bearer);

        String category = idOf(send(mvc, steps, "category create", json(HttpMethod.POST, "/api/taxons", CATEGORY), bearer));
        send(mvc, steps, "category change", json(HttpMethod.PUT, "/api/taxons/" + category, CATEGORY_CHANGE)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "taxon", category)), bearer);
        send(mvc, steps, "category delete", request(HttpMethod.DELETE, "/api/taxons/" + category)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "taxon", category)), bearer);

        String user = register(mvc, "second-" + System.nanoTime() + "@example.com");
        send(mvc, steps, "user delete", request(HttpMethod.DELETE, "/api/users/" + user)
                .header(HttpHeaders.IF_MATCH, versionOf(jdbcClient, "user_information", user)), bearer);
    }

    private static MockHttpServletRequestBuilder json(HttpMethod method, String url, String body) {
        return request(method, url).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletResponse send(MockMvc mvc, Map<String, String> steps, String step, MockHttpServletRequestBuilder request,
                                                String bearer) throws Exception {
        MockHttpServletResponse response = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer)).andReturn().getResponse();
        steps.put(step, String.valueOf(response.getStatus()));
        return response;
    }

    // An id that does not exist stands in for a refused create, so the later steps still reach the missing module.
    private static String idOf(MockHttpServletResponse created) throws Exception {
        return created.getStatus() == 201 ? String.valueOf(JsonScenarioUtils.extractId(created.getContentAsString())) : UNKNOWN_ID;
    }

    private static String versionOf(JdbcClient jdbcClient, String table, String id) {
        long version = id.equals(UNKNOWN_ID) ? 0
                : jdbcClient.sql("SELECT version FROM " + table + " WHERE id = :id").param("id", Long.valueOf(id)).query(Long.class).single();
        return "\"" + version + "\"";
    }

    /** Every operation of the REST adapter as {method, path pattern}, reads first and deletes last. */
    private static List<String[]> operations(RequestMappingHandlerMapping mapping) {
        List<String[]> operations = new ArrayList<>();
        mapping.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getName().startsWith("org.ost.restapi") && info.getPathPatternsCondition() != null) {
                List<String> methods = info.getMethodsCondition().getMethods().isEmpty()
                        ? List.of("GET") : info.getMethodsCondition().getMethods().stream().map(Enum::name).toList();
                methods.forEach(method -> info.getPathPatternsCondition().getPatternValues()
                        .forEach(pattern -> operations.add(new String[]{method, pattern})));
            }
        });
        operations.sort((a, b) -> Integer.compare(order(a[0]), order(b[0])));
        return operations;
    }

    private static int order(String method) {
        return switch (method) {
            case "GET" -> 0;
            case "POST" -> 1;
            case "PUT", "PATCH" -> 2;
            default -> 3;
        };
    }

    private static Throwable rootOf(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root;
    }

    private static String register(MockMvc mvc, String email) throws Exception {
        MockHttpServletResponse registered = mvc.perform(json(HttpMethod.POST, "/api/users",
                "{\"name\":\"Sweep\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(email))).andReturn().getResponse();
        assertThat(registered.getStatus()).as("registration").isEqualTo(201);
        return String.valueOf(JsonScenarioUtils.extractId(registered.getContentAsString()));
    }

    /** Registers a user, makes it an administrator and, where the auth starter is present, issues its API key. */
    private static Credentials registerAdministrator(MockMvc mvc, JdbcClient jdbcClient, boolean issueKey) throws Exception {
        String email = "absence-" + System.nanoTime() + "@example.com";
        String basic = "Basic " + Base64.getEncoder().encodeToString((email + ":password123").getBytes());
        register(mvc, email);
        jdbcClient.sql("UPDATE user_information SET role = 'ADMIN' WHERE email = :email").param("email", email).update();
        if (!issueKey) {
            return new Credentials(basic, null);
        }
        MockHttpServletResponse issued = mvc.perform(request(HttpMethod.POST, "/api/api-keys").header(HttpHeaders.AUTHORIZATION, basic))
                .andReturn().getResponse();
        assertThat(issued.getStatus()).as("key issue").isEqualTo(201);
        return new Credentials(basic, "Bearer " + JsonScenarioUtils.extractStringField(issued.getContentAsString(), "rawKey"));
    }

    private WebApplicationContextRunner runner(String hiddenPackage) {
        List<Class<?>> modules = new ArrayList<>();
        for (String name : ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).getCandidates()) {
            // The MCP adapter reaches the REST API over HTTP and is not part of this check.
            if (name.startsWith("org.ost.") && !name.startsWith("org.ost.mcp.") && (hiddenPackage == null || !name.startsWith(hiddenPackage))) {
                modules.add(load(name));
            }
        }
        modules.add(RestApiTestSupport.class);
        modules.add(AuditingConfig.class);
        List<Class<?>> infrastructure = new ArrayList<>(List.of(RepositoryTestAutoConfig.class.getAnnotation(ImportAutoConfiguration.class).value()));
        infrastructure.addAll(List.of(RestApiTestAutoConfig.class.getAnnotation(ImportAutoConfiguration.class).value()));
        WebApplicationContextRunner runner = new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(infrastructure.toArray(Class<?>[]::new)))
                .withUserConfiguration(modules.toArray(Class<?>[]::new))
                .withPropertyValues(
                        "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "spring.datasource.username=" + POSTGRES.getUsername(),
                        "spring.datasource.password=" + POSTGRES.getPassword(),
                        "spring.datasource.hikari.maximum-pool-size=2",
                        "storage.s3.endpoint=http://localhost:9000",
                        "storage.s3.region=us-east-1",
                        "storage.s3.access-key=test",
                        "storage.s3.secret-key=test",
                        "storage.s3.bucket=test",
                        "storage.s3.public-url=http://localhost:9000/test",
                        "app.public-base-url=http://localhost:8080");
        // AuditLogRepository injects the audit starter's mapper, so without that starter the test wiring supplies a plain one.
        return "org.ost.audit.".equals(hiddenPackage)
                ? runner.withBean("auditObjectMapper", ObjectMapper.class, () -> JsonMapper.builder().build()) : runner;
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Enables JDBC auditing for the created-by and changed-by columns of the entities loaded in this runner's context. */
    @TestConfiguration
    @EnableJdbcAuditing
    static class AuditingConfig {
    }
}
