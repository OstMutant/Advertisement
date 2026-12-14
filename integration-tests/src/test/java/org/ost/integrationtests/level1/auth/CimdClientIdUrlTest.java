package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.ost.auth.server.cimd.CimdClientIdUrl;
import org.ost.auth.server.cimd.InvalidCimdDocumentException;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link CimdClientIdUrl}: no Spring context, no database. */
class CimdClientIdUrlTest {

    @Test
    void parse_httpsAddressWithPath_returnsIt() {
        String clientId = "https://client.example.com/oauth/client.json";

        assertThat(CimdClientIdUrl.parse(clientId, false)).isEqualTo(URI.create(clientId));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://client.example.com/client.json",
            "https://client.example.com",
            "https://client.example.com/",
            "https://user:pw@client.example.com/client.json",
            "https://client.example.com/client.json#frag",
            "https://client.example.com/a/../client.json",
            "https://client.example.com/a/./client.json",
            "https:///client.json",
            "https://exa mple.com/client.json",
            "ftp://client.example.com/client.json"
    })
    void parse_disallowedId_throws(String clientId) {
        assertThatThrownBy(() -> CimdClientIdUrl.parse(clientId, false))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void parse_tooLongId_throws() {
        String clientId = "https://client.example.com/" + "a".repeat(2030);

        assertThat(clientId.length()).isGreaterThan(CimdClientIdUrl.MAX_LENGTH);
        assertThatThrownBy(() -> CimdClientIdUrl.parse(clientId, false))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void parse_httpLoopbackWhenHttpAllowed_returnsIt() {
        String clientId = "http://127.0.0.1:8080/client.json";

        assertThat(CimdClientIdUrl.parse(clientId, true)).isEqualTo(URI.create(clientId));
    }

    @Test
    void looksLikeUrl_httpOrHttps_isTrue() {
        assertThat(CimdClientIdUrl.looksLikeUrl("https://x/y")).isTrue();
        assertThat(CimdClientIdUrl.looksLikeUrl("http://x/y")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"client-1", "ftp://x/y", "urn:client"})
    void looksLikeUrl_otherIds_isFalse(String clientId) {
        assertThat(CimdClientIdUrl.looksLikeUrl(clientId)).isFalse();
    }
}
