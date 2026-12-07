package org.ost.integrationtests.level3.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerStatelessAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.StatelessToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.StatelessServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStatelessWebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.test.context.TestPropertySource;

/** The MCP end-to-end checks with the server mode the cluster uses, which keeps no session. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STATELESS")
@ImportAutoConfiguration({
        StatelessToolCallbackConverterAutoConfiguration.class,
        StatelessServerSpecificationFactoryAutoConfiguration.class,
        McpServerStatelessAutoConfiguration.class,
        McpServerStatelessWebMvcAutoConfiguration.class
})
class McpStatelessEndToEndTest extends AbstractMcpEndToEndTest {

    @Override
    boolean keepsSessions() {
        return false;
    }

    @Test
    void getMe_withoutKey_isRefusedWith401() throws Exception {
        assertAnonymousGetMeIsAToolError();
    }
}
