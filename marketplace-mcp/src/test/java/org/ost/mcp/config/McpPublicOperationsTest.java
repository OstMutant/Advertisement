package org.ost.mcp.config;

import org.assertj.core.api.ThrowingConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.ost.mcptest.McpPassProbeConfig;
import org.ost.mcptest.McpSecurityEnabler;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the public tool set collected from the real tool beans, through a class proxy, and before collection. */
class McpPublicOperationsTest {

    private static final Set<String> PUBLIC_OPERATIONS = Set.of("getAdvertisement", "getAdvertisementContact", "getHealth",
            "getProviderProfile", "getProviderProfileContact", "getProviderProfileFeedbackAggregate", "getSitemap", "getTaxon",
            "listAdvertisementMedia", "listAdvertisements", "listProviderProfileFeedback", "listProviderProfiles", "listTaxons",
            "registerUser", "revealAdvertisementContact", "revealProviderProfileContact");
    private static final String METADATA = "https://passes.example.test/.well-known/oauth-protected-resource/mcp";

    @Test
    void realToolBeans_giveTheSixteenPublicOperations() {
        withRealTools(operations -> {
            assertThat(operations.names()).isEqualTo(PUBLIC_OPERATIONS);
            assertThat(operations.isPublic("listTaxons")).isTrue();
            assertThat(operations.isPublic("createAdvertisement")).isFalse();
            assertThat(operations.isPublic("getMe")).isFalse();
        });
    }

    @ParameterizedTest
    @CsvSource({
            "registerUser, 200",
            "revealAdvertisementContact, 200",
            "revealProviderProfileContact, 200",
            "createAdvertisement, 401",
            "getMe, 401"
    })
    void anonymousCallOverTheRealToolSet_isChallengedOnlyForASecuredOperation(String tool, int expected) {
        withRealTools(operations -> {
            McpLazySignInFilter filter = new McpLazySignInFilter(operations, new McpChallengeEntryPoint(METADATA));
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
            request.setContent("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"%s\"}}"
                    .formatted(tool).getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, new MockFilterChain());

            assertThat(response.getStatus()).isEqualTo(expected);
        });
    }

    private static void withRealTools(ThrowingConsumer<McpPublicOperations> assertions) {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class, McpAutoConfiguration.class))
                .withUserConfiguration(McpSecurityEnabler.class)
                .run(context -> assertions.accept(context.getBean(McpPublicOperations.class)));
    }

    @Test
    void proxiedToolBean_isReadThroughToItsClass() {
        ProxyFactory proxy = new ProxyFactory(new McpPassProbeConfig.ProbeTools());
        proxy.setProxyTargetClass(true);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("probeTools", proxy.getProxy());
        McpPublicOperations operations = new McpPublicOperations(beans);

        operations.afterSingletonsInstantiated();

        assertThat(operations.names()).containsExactly("listTaxons");
    }

    @Test
    void beforeCollection_failsFast() {
        McpPublicOperations operations = new McpPublicOperations(new StaticListableBeanFactory());

        assertThatThrownBy(() -> operations.isPublic("listTaxons")).isInstanceOf(IllegalStateException.class);
    }
}
