package org.ost.restapi.config;

import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.ost.restapi.api.error.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/** Writes the JSON error body of a refusal decided in the security filters, which never reaches {@code ApiExceptionHandler}. */
@UtilityClass
class FilterErrorResponse {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    void write(@NonNull HttpServletResponse response, @NonNull HttpStatus status, @NonNull String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(MAPPER.writeValueAsString(new ErrorResponse(message)));
    }
}
