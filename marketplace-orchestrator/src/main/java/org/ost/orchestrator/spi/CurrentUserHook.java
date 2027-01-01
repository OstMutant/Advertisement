package org.ost.orchestrator.spi;

import org.ost.platform.user.dto.UserDto;

import java.util.Optional;

/** Resolves the authenticated user and their stored locale for the current request. */
public interface CurrentUserHook {
    Optional<UserDto> getCurrentUser();

    Optional<String> getCurrentUserLocale();
}
