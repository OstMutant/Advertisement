package org.ost.auth.server.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.cimd.CimdClientIdUrl;
import org.ost.platform.auth.dto.SignInClientDto;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Optional;

/** Reads a registered client through the client repository and shows it as a name and a host: the host of the client id for a URL client, otherwise of the first redirect address. */
@RequiredArgsConstructor
public class SignInClientService {

    @NonNull private final RegisteredClientRepository clients;

    public Optional<SignInClientDto> describe(@NonNull String clientId) {
        return Optional.ofNullable(clients.findByClientId(clientId))
                .flatMap(client -> hostOf(client).map(host -> new SignInClientDto(nameOf(client), host)));
    }

    private static String nameOf(RegisteredClient client) {
        return StringUtils.hasText(client.getClientName()) ? client.getClientName() : client.getClientId();
    }

    private static Optional<String> hostOf(RegisteredClient client) {
        String address = CimdClientIdUrl.looksLikeUrl(client.getClientId())
                ? client.getClientId()
                : client.getRedirectUris().stream().findFirst().orElse(null);
        return Optional.ofNullable(address).map(URI::create).map(URI::getHost).filter(StringUtils::hasText);
    }
}
