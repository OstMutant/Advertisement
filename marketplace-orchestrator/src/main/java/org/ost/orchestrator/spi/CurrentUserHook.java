package org.ost.orchestrator.spi;

import org.ost.platform.user.dto.UserDto;

import java.util.Optional;

/**
 * Resolves the authenticated user and their stored locale for the current request. Implemented by
 * marketplace-app's AuthContextService from the Spring Security principal, and wrapped by CurrentUserService.
 */
public interface CurrentUserHook {
    Optional<UserDto> getCurrentUser();

    Optional<String> getCurrentUserLocale();
}
