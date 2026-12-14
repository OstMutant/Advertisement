package org.ost.platform.user.model;

import org.ost.platform.user.dto.UserDto;

/**
 * Current-request principal contract, implemented by user-spring-boot-starter's UserPrincipal record.
 */
public interface AuthenticatedPrincipal {
    UserDto toUserDto();

    String locale();
}
