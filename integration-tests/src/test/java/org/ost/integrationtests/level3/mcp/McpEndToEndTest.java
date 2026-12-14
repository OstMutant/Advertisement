package org.ost.integrationtests.level3.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.ToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStreamableHttpWebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.test.context.TestPropertySource;

/** The MCP end-to-end checks with the default server mode, which keeps a session in the instance. */
@TestPropertySource(properties = "spring.ai.mcp.server.protocol=STREAMABLE")
@ImportAutoConfiguration({
        McpServerSpecificationFactoryAutoConfiguration.class,
        McpServerAutoConfiguration.class,
        McpServerStreamableHttpWebMvcAutoConfiguration.class,
        ToolCallbackConverterAutoConfiguration.class
})
class McpEndToEndTest extends AbstractMcpEndToEndTest {

    @Override
    boolean keepsSessions() {
        return true;
    }

    @Test
    void getMe_withoutKey_isRefusedWith401() throws Exception {
        assertAnonymousGetMeIsAToolError();
    }
}
