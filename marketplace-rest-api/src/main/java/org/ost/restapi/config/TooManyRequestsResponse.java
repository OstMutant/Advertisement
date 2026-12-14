package org.ost.restapi.config;

import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.io.IOException;

/** Writes the 429 JSON response with {@code Retry-After} for the rate-limit filters. */
@UtilityClass
class TooManyRequestsResponse {

    void write(@NonNull HttpServletResponse response, @NonNull TooManyAttemptsException ex) throws IOException {
        ex.retryAfter().ifPresent(window -> response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(window.toSeconds())));
        FilterErrorResponse.write(response, HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }
}
