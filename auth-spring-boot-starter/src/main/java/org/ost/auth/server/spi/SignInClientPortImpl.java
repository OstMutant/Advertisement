package org.ost.auth.server.spi;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.services.SignInClientService;
import org.ost.platform.auth.dto.SignInClientDto;
import org.ost.platform.auth.spi.SignInClientPort;

import java.util.Optional;

/** Pure delegation implementing {@link SignInClientPort} -- no business logic of its own. */
@RequiredArgsConstructor
public class SignInClientPortImpl implements SignInClientPort {

    @NonNull private final SignInClientService service;

    @Override
    public Optional<SignInClientDto> describe(@NonNull String clientId, @NonNull String state, @NonNull String principalName) {
        return service.describe(clientId, state, principalName);
    }
}
