package org.ost.mcp.config;

import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.ost.mcptest.McpPassProbeConfig;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Drives {@link McpLazySignInFilter} directly where the servlet stack hides the case: a body of unknown length, a body that must not be read, and the replay through the reader. */
class McpLazySignInFilterTest {

    private static final String METADATA = "https://passes.example.test/.well-known/oauth-protected-resource/mcp";
    private static final String READ = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"listTaxons\"}}";
    private static final String WRITE = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"createAdvertisement\"}}";

    private final McpLazySignInFilter filter = new McpLazySignInFilter(publicOperations(), new McpChallengeEntryPoint(METADATA));

    @Test
    void bodyOfUnknownLengthOverTheLimit_isChallengedAfterReadingOneByteMore() throws Exception {
        int total = McpLazySignInFilter.BODY_LIMIT * 3;
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent((READ + " ".repeat(total - READ.length())).getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
        assertThat(request.getInputStream().readAllBytes()).hasSize(total - McpLazySignInFilter.BODY_LIMIT - 1);
    }

    @Test
    void requestWithAuthorization_isPassedWithoutReadingTheBody() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp") {
            @Override
            public ServletInputStream getInputStream() {
                throw new IllegalStateException("The body must not be read");
            }
        };
        request.addHeader("Authorization", "Bearer abcDEF123_-key");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void publicRead_isReplayedThroughTheStreamAndTheReader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContent(READ.getBytes(StandardCharsets.UTF_8));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest().getInputStream().readAllBytes()).isEqualTo(READ.getBytes(StandardCharsets.UTF_8));
        assertThat(chain.getRequest().getReader().readLine()).isEqualTo(READ);
    }

    @Test
    void write_isChallengedWithMetadataAndScope() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContent(WRITE.getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate"))
                .isEqualTo("Bearer resource_metadata=\"" + METADATA + "\", scope=\"marketplace.own\"");
    }

    @Test
    void postOutsideMcp_isNotExamined() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/.well-known/oauth-protected-resource/mcp");
        request.setContent(WRITE.getBytes(StandardCharsets.UTF_8));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
    }

    private static McpPublicOperations publicOperations() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("probeTools", new McpPassProbeConfig.ProbeTools());
        McpPublicOperations operations = new McpPublicOperations(beans);
        operations.afterSingletonsInstantiated();
        return operations;
    }
}
