package org.ost.platform.auth.dto;

import lombok.NonNull;

/** What the consent page shows of one pending authorization: the client's name, where its access is sent (a host, or {@code scheme:} for an app address), the host of a URL client id or null, and the requested ui_locales or null. */
public record SignInClientDto(@NonNull String name, @NonNull String redirectTarget, String clientHost, String uiLocales) {
}
