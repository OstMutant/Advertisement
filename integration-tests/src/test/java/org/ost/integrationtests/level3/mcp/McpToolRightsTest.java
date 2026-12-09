package org.ost.integrationtests.level3.mcp;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.PassIssuerStub;
import org.ost.mcp.tools.ToolDescriptions;
import org.ost.orchestrator.services.ActorIdentityService;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

/** Ties what the tool descriptions say a sign-in pass cannot do to what REST answers: every tool marked as role-only or key-only refuses an administrator's pass and does not refuse that administrator's API key, and a refused review of one's own provider profile carries the server's reason. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STREAMABLE")
@ImportAutoConfiguration({
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
class McpToolRightsTest extends AbstractMcpEndToEndTest {

    private static final PassIssuerStub PASSES = new PassIssuerStub();
    private static final String TRANSLATIONS = "[{\"locale\":\"en\",\"name\":\"Rights %d\",\"description\":\"d\"},"
            + "{\"locale\":\"uk\",\"name\":\"Права %d\",\"description\":\"d\"}]";

    @Autowired private ActorIdentityService actorIdentityService;

    @DynamicPropertySource
    static void passSettings(DynamicPropertyRegistry registry) {
        PASSES.registerSettings(registry);
    }

    @AfterAll
    static void stopKeyServer() {
        PASSES.stop();
    }

    @Override
    boolean keepsSessions() {
        return true;
    }

    @Test
    void getMe_withoutKey_isRefusedWith401() throws Exception {
        assertAnonymousGetMeIsChallenged();
    }

    @Test
    void toolsThatSayAPassIsRefused_refuseIt_andAcceptTheSameAdministratorsKey() throws Exception {
        Map<String, String> arguments = argumentsOfTheMarkedTools();
        assertThat(markedTools()).containsExactlyInAnyOrderElementsOf(arguments.keySet());
        String pass = "Bearer " + PASSES.sign(PASSES.claims(actorIdentityService.subjectFor(PassIssuerStub.ISSUER, userId))
                .audience(PassIssuerStub.MCP_AUDIENCE).build());

        assertSoftly(softly -> arguments.forEach((tool, args) -> {
            softly.assertThat(answer(tool, args, pass)).as("%s with an administrator's pass", tool).startsWith("HTTP 403");
            softly.assertThat(answer(tool, args, "Bearer " + rawKey)).as("%s with that administrator's key", tool).doesNotStartWith("HTTP 403");
        }));
    }

    @Test
    void refusalOfOnesOwnProfileReview_carriesTheServersReason() throws Exception {
        String bearer = "Bearer " + rawKey;
        long profileId = mcp.callTool("createProviderProfile", "{\"kind\":\"MASTER\"}", bearer)
                .path("structuredContent").path("item").path("id").asLong();

        String refusal = answer("createProviderProfileFeedback",
                "{\"id\":%d,\"rating\":5,\"text\":\"Reviewing my own profile\"}".formatted(profileId), bearer);

        assertThat(refusal).startsWith("HTTP 403").contains("Cannot review your own provider profile");
    }

    private Set<String> markedTools() throws Exception {
        Set<String> marked = new LinkedHashSet<>();
        for (JsonNode tool : mcp.result(mcp.post(mcp.request("tools/list", "{}"), null)).path("tools")) {
            String description = tool.path("description").asString();
            if (description.contains(ToolDescriptions.ROLE_ONLY.strip()) || description.contains(ToolDescriptions.API_KEY_ONLY.strip())) {
                marked.add(tool.path("name").asString());
            }
        }
        return marked;
    }

    // A tool marked in its description must be listed here, so a new one fails the test until it is covered.
    private Map<String, String> argumentsOfTheMarkedTools() throws Exception {
        JsonNode taxon = mcp.callTool("createTaxon", "{\"type\":\"CATEGORY\",\"translations\":" + TRANSLATIONS.formatted(1, 1) + "}",
                "Bearer " + rawKey).path("structuredContent");
        long taxonId = taxon.path("item").path("id").asLong();
        String etag = MAPPER.writeValueAsString(taxon.path("etag").asString());
        long otherUser = mcp.callTool("registerUser", "{\"name\":\"Other\",\"email\":\"rights-%d@example.com\",\"password\":\"password123\"}"
                .formatted(System.nanoTime()), null).path("structuredContent").path("item").path("id").asLong();

        Map<String, String> arguments = new LinkedHashMap<>();
        arguments.put("getAuditTimeline", "{}");
        arguments.put("listUsers", "{}");
        arguments.put("getModerationQueue", "{}");
        arguments.put("approveFeedback", "{\"id\":999999999}");
        arguments.put("confirmFeedbackViolation", "{\"id\":999999999}");
        arguments.put("approveFeedbackReply", "{\"id\":999999999}");
        arguments.put("confirmFeedbackReplyViolation", "{\"id\":999999999}");
        arguments.put("createTaxon", "{\"type\":\"CATEGORY\",\"translations\":" + TRANSLATIONS.formatted(2, 2) + "}");
        arguments.put("updateTaxon", "{\"id\":%d,\"etag\":%s,\"translations\":%s}".formatted(taxonId, etag, TRANSLATIONS.formatted(3, 3)));
        arguments.put("restoreTaxonFromSnapshot", "{\"id\":%d,\"snapshotId\":999999999,\"etag\":%s}".formatted(taxonId, etag));
        arguments.put("deleteTaxon", "{\"id\":%d,\"etag\":%s}".formatted(taxonId, etag));
        arguments.put("restoreTaxon", "{\"id\":%d}".formatted(taxonId));
        arguments.put("listApiKeys", "{}");
        arguments.put("revokeApiKey", "{\"id\":999999999}");
        arguments.put("deleteUser", "{\"id\":%d}".formatted(otherUser));
        return arguments;
    }

    // The first text of a tool answer, or "ok" for a success.
    private String answer(String tool, String args, String authorization) {
        try {
            JsonNode result = mcp.callTool(tool, args, authorization);
            return result.path("isError").asBoolean() ? result.path("content").path(0).path("text").asString() : "ok";
        } catch (Exception e) {
            throw new IllegalStateException(tool, e);
        }
    }
}
