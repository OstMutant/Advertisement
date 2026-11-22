package org.ost.integrationtests.level3.restapi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.integrationtests.support.AbstractRestApiScenarioTest;
import org.ost.integrationtests.support.Level3ScenarioTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A request that names a taxon that does not exist, or omits a required header, is a 400 in the error format, never a server error. */
@Level3ScenarioTest
class RequestValidationScenarioTest extends AbstractRestApiScenarioTest {

    private static final long UNKNOWN_TAXON_ID = 999_999L;

    static Stream<Arguments> unknownTaxonRequests() {
        return Stream.of(
                arguments(named("advertisement with an unknown category", "/api/advertisements"),
                        "{\"title\":\"Ad\",\"description\":\"Desc\",\"adKind\":\"OFFER\",\"categoryIds\":[" + UNKNOWN_TAXON_ID + "]}"),
                arguments(named("advertisement with an unknown city", "/api/advertisements"),
                        "{\"title\":\"Ad\",\"description\":\"Desc\",\"adKind\":\"OFFER\",\"cityTaxonId\":" + UNKNOWN_TAXON_ID + "}"),
                arguments(named("provider profile with an unknown category", "/api/provider-profiles"),
                        "{\"kind\":\"MASTER\",\"about\":\"About\",\"categoryIds\":[" + UNKNOWN_TAXON_ID + "]}"),
                arguments(named("provider profile with an unknown city", "/api/provider-profiles"),
                        "{\"kind\":\"MASTER\",\"about\":\"About\",\"cityTaxonId\":" + UNKNOWN_TAXON_ID + "}"));
    }

    @ParameterizedTest
    @MethodSource("unknownTaxonRequests")
    void create_withAnUnknownTaxon_isBadRequestNamingIt(String path, String body) throws Exception {
        RegisteredUser user = registerAdministratorAndIssueApiKey("Owner");

        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString(String.valueOf(UNKNOWN_TAXON_ID))));
    }

    @Test
    void update_withoutIfMatch_isBadRequestInTheErrorFormat() throws Exception {
        RegisteredUser user = registerAdministratorAndIssueApiKey("Owner");

        mockMvc.perform(put("/api/advertisements/1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Ad\",\"description\":\"Desc\",\"adKind\":\"OFFER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("If-Match")));
    }
}
