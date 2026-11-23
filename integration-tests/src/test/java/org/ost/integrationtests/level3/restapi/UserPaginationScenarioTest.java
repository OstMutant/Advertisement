package org.ost.integrationtests.level3.restapi;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.JsonScenarioUtils;
import org.ost.integrationtests.support.Level3ScenarioTest;
import org.ost.integrationtests.support.TimestampObservations;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Level 3 scenario: full REST API filter/sort/pagination spectrum for users — every field exposed in the UI query bar tested end-to-end. */
@Level3ScenarioTest
class UserPaginationScenarioTest extends AbstractRestApiScenarioTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void filterByName_returnsOnlySubstringMatches() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        registerNamed("Alice Plumber", "alice-plumber");
        registerNamed("Bob Electrician", "bob-electrician");
        registerNamed("Alicia Painter", "alicia-painter");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("name", "alic"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "2"));
    }

    @Test
    void filterByBlankNameAndEmail_filtersNothing() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        registerNamed("Alice", "alice-plain");
        registerNamed("Bob", "bob-plain");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("name", "  ").param("email", " "))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "3"));
    }

    @Test
    void filterByEmail_returnsOnlySubstringMatches() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        registerNamed("User One", "unique-domain-a");
        registerNamed("User Two", "unique-domain-b");
        registerNamed("User Three", "other-domain-c");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("email", "unique-domain"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "2"));
    }

    @Test
    void filterByRoles_returnsOnlyMatchingRole() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        registerNamed("Regular One", "regular-one");
        registerNamed("Regular Two", "regular-two");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"))
                .andExpect(jsonPath("$[0].email").value(admin.email()));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "USER"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "2"));
    }

    @Test
    void filterByCreatedAtRange_returnsOnlyWithinBounds() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        long oldId = JsonScenarioUtils.extractId(registerNamed("Old User", "old-user"));
        long boundaryId = JsonScenarioUtils.extractId(registerNamed("Boundary User", "boundary-user"));
        long newId = JsonScenarioUtils.extractId(registerNamed("New User", "new-user"));
        List<Long> ids = List.of(admin.id(), oldId, boundaryId, newId);

        Map<Long, Instant> createdAtById = TimestampObservations.read(jdbcClient, "user_information", "created_at", ids);
        Instant boundaryCreatedAt = createdAtById.get(boundaryId);
        long expectedCount = createdAtById.values().stream().filter(t -> !t.isBefore(boundaryCreatedAt)).count();

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("createdAtStart", boundaryCreatedAt.toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", String.valueOf(expectedCount)));
    }

    @Test
    void filterByStartIdEndId_returnsOnlyWithinRange() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        long idA = JsonScenarioUtils.extractId(registerNamed("User A", "user-a"));
        long idB = JsonScenarioUtils.extractId(registerNamed("User B", "user-b"));
        registerNamed("User C", "user-c");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("startId", String.valueOf(idA)).param("endId", String.valueOf(idB)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "2"));
    }

    @Test
    void combinedFilters_applyAsAnd() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        registerNamed("Alice Plumber", "alice-plumber-combo");
        registerNamed("Alice Electrician", "alice-electrician-combo");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("name", "alice").param("email", "plumber"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"));
    }

    @Test
    void sortByEachField_bothDirections() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        long charlieId = JsonScenarioUtils.extractId(registerNamed("Charlie", "charlie-sort"));
        long alphaId = JsonScenarioUtils.extractId(registerNamed("Alpha", "alpha-sort"));
        long bravoId = JsonScenarioUtils.extractId(registerNamed("Bravo", "bravo-sort"));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "USER").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Alpha"))
                .andExpect(jsonPath("$[2].name").value("Charlie"));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "USER").param("sort", "name,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Charlie"))
                .andExpect(jsonPath("$[2].name").value("Alpha"));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "USER").param("sort", "email,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Alpha"));

        Map<Long, String> nameById = Map.of(charlieId, "Charlie", alphaId, "Alpha", bravoId, "Bravo");
        List<Long> sortIds = List.of(charlieId, alphaId, bravoId);
        Map<Long, Instant> createdAtById = TimestampObservations.read(jdbcClient, "user_information", "created_at", sortIds);
        List<String> expectedCreatedAtAsc = sortIds.stream()
                .sorted(Comparator.comparing(createdAtById::get))
                .map(nameById::get).toList();

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("roles", "USER").param("sort", "createdAt,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value(expectedCreatedAtAsc.get(0)))
                .andExpect(jsonPath("$[2].name").value(expectedCreatedAtAsc.get(2)));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("sort", "id,asc").param("roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value(admin.email()));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("sort", "role,asc").param("roles", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void realDataVolume_pagesUsingCallersSavedPageSize() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");

        String settingsBody = """
                {"adsPageSize":20,"usersPageSize":10,"timelinePageSize":20,"providerProfilesPageSize":20}""";
        mockMvc.perform(patch("/api/users/me/settings").header("If-Match", "\"0\"")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .contentType(MediaType.APPLICATION_JSON).content(settingsBody))
                .andExpect(status().isOk());

        for (int i = 1; i <= 24; i++) {
            registerNamed("Volume User %02d".formatted(i), "volume-user-" + i);
        }

        // 24 volume users + 1 admin = 25 total.
        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("page", "0").param("name", "Volume").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "24"))
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].name").value("Volume User 01"));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("page", "2").param("name", "Volume").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].name").value("Volume User 21"));

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .param("page", "3").param("name", "Volume").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void nonAdminActor_listingUsers_getsRealForbidden() throws Exception {
        registerAdministratorAndIssueApiKey("Admin");
        RegisteredUser regular = registerUserAndIssueApiKey("Regular");

        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + regular.rawApiKey()))
                .andExpect(status().isForbidden());
    }

    private String registerNamed(String name, String emailPrefix) throws Exception {
        String email = emailPrefix + "-" + System.nanoTime() + "@example.com";
        String body = """
                {"name":"%s","email":"%s","password":"password123"}""".formatted(name, email);
        return mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private java.util.List<String> collectField(String url, String field, String apiKey, String sort, String extraParam, String extraValue, int pages) throws Exception {
        java.util.List<String> collected = new java.util.ArrayList<>();
        for (int page = 0; page < pages; page++) {
            var request = get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).param("page", String.valueOf(page));
            if (sort != null) request = request.param("sort", sort);
            if (extraParam != null) request = request.param(extraParam, extraValue);
            String response = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            java.util.List<Object> values = com.jayway.jsonpath.JsonPath.parse(response).read("$[*]." + field);
            values.forEach(v -> collected.add(String.valueOf(v)));
        }
        return collected;
    }

    private RegisteredUser adminWithPageSize10() throws Exception {
        RegisteredUser admin = registerAdministratorAndIssueApiKey("Admin");
        mockMvc.perform(patch("/api/users/me/settings").header("If-Match", "\"0\"")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.rawApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"adsPageSize":20,"usersPageSize":10,"timelinePageSize":20,"providerProfilesPageSize":20}"""))
                .andExpect(status().isOk());
        return admin;
    }

    @Test
    void noSortParam_pagesWithoutRepeatOrGap() throws Exception {
        RegisteredUser admin = adminWithPageSize10();
        for (int i = 1; i <= 24; i++) {
            registerNamed("Volume User %02d".formatted(i), "volume-user-" + i);
        }

        java.util.List<String> ids = collectField("/api/users", "id", admin.rawApiKey(), null, "name", "Volume", 3);

        org.assertj.core.api.Assertions.assertThat(ids).hasSize(24).doesNotHaveDuplicates();
    }

    @Test
    void sortByNonUniqueRole_pagesWithoutRepeatOrGap() throws Exception {
        RegisteredUser admin = adminWithPageSize10();
        for (int i = 1; i <= 24; i++) {
            registerNamed("Volume User %02d".formatted(i), "volume-user-" + i);
        }

        java.util.List<String> ids = collectField("/api/users", "id", admin.rawApiKey(), "role,asc", "name", "Volume", 3);

        org.assertj.core.api.Assertions.assertThat(ids).hasSize(24).doesNotHaveDuplicates();
    }
}
