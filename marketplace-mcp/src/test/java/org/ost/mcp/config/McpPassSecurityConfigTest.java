package org.ost.mcp.config;

import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.mcptest.McpPassProbeConfig;
import org.ost.mcptest.TestPassIssuer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the real {@link McpSecurityConfig} chain with an issuer set: the metadata document, the 401 challenge for a bad pass, and the requests that stay allowed. */
@SpringJUnitWebConfig(McpPassProbeConfig.class)
class McpPassSecurityConfigTest {

    private static final String METADATA_URL = TestPassIssuer.ISSUER + "/.well-known/oauth-protected-resource/mcp";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    private MockMvc mockMvc;

    private final TestPassIssuer issuer = TestPassIssuer.shared();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
    }

    @Test
    void metadataDocument_describesTheResource() throws Exception {
        mockMvc.perform(get("/.well-known/oauth-protected-resource/mcp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resource").value(TestPassIssuer.RESOURCE))
                .andExpect(jsonPath("$.authorization_servers.length()").value(1))
                .andExpect(jsonPath("$.authorization_servers[0]").value(TestPassIssuer.ISSUER))
                .andExpect(jsonPath("$.scopes_supported.length()").value(1))
                .andExpect(jsonPath("$.scopes_supported[0]").value("marketplace.own"))
                .andExpect(jsonPath("$.bearer_methods_supported.length()").value(1))
                .andExpect(jsonPath("$.bearer_methods_supported[0]").value("header"))
                .andExpect(jsonPath("$.tls_client_certificate_bound_access_tokens").value(false));
    }

    @Test
    void validPass_passesTheChain() throws Exception {
        mockMvc.perform(post("/mcp").header("Authorization", "Bearer " + issuer.sign(issuer.claims().build())))
                .andExpect(status().isOk());
    }

    @Test
    void expiredPass_getsAChallengeNamingTheMetadata() throws Exception {
        JWTClaimsSet claims = issuer.claims().expirationTime(Date.from(Instant.now().minus(1, ChronoUnit.HOURS))).build();

        mockMvc.perform(post("/mcp").header("Authorization", "Bearer " + issuer.sign(claims)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("resource_metadata=\"" + METADATA_URL + "\"")));
    }

    @Test
    void garbagePass_getsAChallengeNamingTheMetadata() throws Exception {
        mockMvc.perform(post("/mcp").header("Authorization", "Bearer not.a.pass"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("resource_metadata=\"" + METADATA_URL + "\"")));
    }

    @Test
    void passForAnotherAudience_isRefused() throws Exception {
        String pass = issuer.sign(issuer.claims().audience(TestPassIssuer.ISSUER + "/api").build());

        mockMvc.perform(post("/mcp").header("Authorization", "Bearer " + pass))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiKey_isNotCheckedHere() throws Exception {
        mockMvc.perform(post("/mcp").header("Authorization", "Bearer abcDEF123_-key")).andExpect(status().isOk());
    }

    @Test
    void anonymousRequest_staysAllowed() throws Exception {
        mockMvc.perform(post("/mcp")).andExpect(status().isOk());
    }
}
