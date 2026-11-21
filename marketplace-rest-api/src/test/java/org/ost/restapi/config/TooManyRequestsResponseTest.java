package org.ost.restapi.config;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.restapi.api.error.ErrorResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link TooManyRequestsResponse} writes a 429 body that parses back to the exact exception message, even when it contains quotes and backslashes. */
class TooManyRequestsResponseTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Test
    void messageWithQuoteAndBackslash_isWrittenAsValidJsonWithTheSameMessage() throws Exception {
        String message = "Blocked \"client\" with path C:\\tmp";
        MockHttpServletResponse response = new MockHttpServletResponse();

        TooManyRequestsResponse.write(response, new TooManyAttemptsException(message, Duration.ofMinutes(1)));

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
        assertThat(MAPPER.readValue(response.getContentAsString(), ErrorResponse.class).message()).isEqualTo(message);
    }
}
