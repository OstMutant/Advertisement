package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.auth.dto.SignInClientDto;
import org.ost.platform.auth.spi.SignInClientPort;
import org.ost.platform.core.ComponentFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Wraps {@link SignInClientPort} so the consent page reads who asks for access without holding the port; an absent sign-in server gives an empty answer. */
@Service
@RequiredArgsConstructor
public class SignInClientLookupService {

    private final ComponentFactory<SignInClientPort> signInClientPortFactory;

    public Optional<SignInClientDto> describe(@NonNull String clientId, @NonNull String state, @NonNull String principalName) {
        return signInClientPortFactory.findIfAvailable().flatMap(port -> port.describe(clientId, state, principalName));
    }
}
