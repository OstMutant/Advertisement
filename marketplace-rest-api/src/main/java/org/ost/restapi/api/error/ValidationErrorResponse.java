package org.ost.restapi.api.error;

import java.util.Map;

/** Per-field error body for a failed {@code @Valid} body or a merge-patch that breaks a constraint. */
public record ValidationErrorResponse(Map<String, String> fieldErrors) {
}
