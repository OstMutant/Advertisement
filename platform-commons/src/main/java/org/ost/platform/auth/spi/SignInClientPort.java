package org.ost.platform.auth.spi;

import lombok.NonNull;
import org.ost.platform.auth.dto.SignInClientDto;

import java.util.Optional;

/**
 * Describes a client registered at the sign-in server (its display name and host) so the consent page can show who asks for access.
 * Implementation lives in auth-spring-boot-starter.
 */
public interface SignInClientPort {

    /** Returns the client's display data, or empty when no client has this id or none of its addresses has a host. */
    Optional<SignInClientDto> describe(@NonNull String clientId);
}
