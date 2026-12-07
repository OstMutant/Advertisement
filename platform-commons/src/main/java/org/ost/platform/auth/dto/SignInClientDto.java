package org.ost.platform.auth.dto;

import lombok.NonNull;

/**
 * What the consent page shows about one pending authorization: the client's self-chosen name, where this authorization
 * sends the access (a host, or {@code scheme:} for an app address), and the host of the client id, {@code null} unless the id is a URL.
 */
public record SignInClientDto(@NonNull String name, @NonNull String redirectTarget, String clientHost) {
}
