package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.resource.InvalidResourceException;
import org.ost.integrationtests.support.AuthServerTestFixtures;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link AllowedResources}: no Spring context, no database. */
class AllowedResourcesTest {

    private final AllowedResources resources = new AllowedResources(AuthServerTestFixtures.properties());

    @Test
    void resolve_null_isEmpty() {
        assertThat(resources.resolve(null)).isEqualTo(Optional.empty());
    }

    @Test
    void resolve_singleAllowedString_returnsIt() {
        assertThat(resources.resolve("https://id.example.com/api")).isEqualTo(Optional.of("https://id.example.com/api"));
    }

    @Test
    void resolve_singleAllowedInList_returnsIt() {
        assertThat(resources.resolve(List.of("https://id.example.com/mcp")))
                .isEqualTo(Optional.of("https://id.example.com/mcp"));
    }

    @Test
    void resolve_severalResources_throwsInvalidResourceException() {
        assertThatThrownBy(() -> resources.resolve(new String[]{"https://id.example.com/api", "https://id.example.com/mcp"}))
                .isInstanceOf(InvalidResourceException.class);
    }

    @Test
    void resolve_foreignResource_throwsInvalidResourceException() {
        assertThatThrownBy(() -> resources.resolve("https://evil.example.com/api"))
                .isInstanceOf(InvalidResourceException.class);
    }

    @Test
    void defaultAudience_isMcpAddress() {
        assertThat(resources.defaultAudience()).isEqualTo("https://id.example.com/mcp");
    }
}
