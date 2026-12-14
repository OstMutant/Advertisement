package org.ost.platform.auth.spi;

import lombok.NonNull;
import org.ost.platform.auth.dto.SignInClientDto;

import java.util.Optional;

/**
 * Describes the client of one authorization awaiting consent at the sign-in server (its name and where the access will be sent) so the consent page can show who asks.
 * Implementation lives in auth-spring-boot-starter.
 */
public interface SignInClientPort {

    /** Returns the display data, or empty unless {@code state} names a pending authorization of this client and this person whose redirect address is determined. */
    Optional<SignInClientDto> describe(@NonNull String clientId, @NonNull String state, @NonNull String principalName);
}
