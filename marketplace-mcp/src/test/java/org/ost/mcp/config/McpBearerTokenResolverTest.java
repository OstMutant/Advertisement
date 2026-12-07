package org.ost.mcp.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks that only a bearer value containing a dot is treated as a signed pass. */
class McpBearerTokenResolverTest {

    private final McpBearerTokenResolver resolver = new McpBearerTokenResolver();

    @Test
    void valueWithoutDot_isLeftToTheRestApi() {
        assertThat(resolver.resolve(bearer("abc_DEF-123"))).isNull();
    }

    @Test
    void jwtShapedValue_isResolved() {
        assertThat(resolver.resolve(bearer("aaa.bbb.ccc"))).isEqualTo("aaa.bbb.ccc");
    }

    @Test
    void noAuthorizationHeader_resolvesNothing() {
        assertThat(resolver.resolve(new MockHttpServletRequest())).isNull();
    }

    @Test
    void basicHeader_resolvesNothing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic YTpi.Yg");
        assertThat(resolver.resolve(request)).isNull();
    }

    private static MockHttpServletRequest bearer(String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + value);
        return request;
    }
}
