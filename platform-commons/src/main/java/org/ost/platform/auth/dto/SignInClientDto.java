package org.ost.platform.auth.dto;

import lombok.NonNull;

/** What the consent page shows about a client asking to sign a person in: its display name and the host it is reached at. */
public record SignInClientDto(@NonNull String name, @NonNull String host) {
}
