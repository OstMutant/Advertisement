package org.ost.auth.server.cimd;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/** Serves clients whose id is a URL from their metadata document (cached, stored on each fresh read, the stored copy standing in only while the document cannot be reached or no fetch permit is free, a refusal or an unreachable address remembered for a minute) and every other client from the stored table. A client whose document was found gone or invalid is marked in the store and no stored copy stands in for it until a successful read. Each fetch is charged to the caller's address; over the limit the lookup is a {@link TooManyAttemptsException}. */
@Slf4j
public class CimdRegisteredClientRepository implements RegisteredClientRepository {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final Duration REFUSAL_TTL = Duration.ofSeconds(60);
    private static final Duration UNREACHABLE_TTL = Duration.ofSeconds(60);
    private static final long CACHE_MAX_SIZE = 10_000;
    private static final String WITHDRAWN_SETTING = "marketplace.client.withdrawn";

    private final RegisteredClientRepository stored;
    private final CimdClientResolver resolver;
    private final RateLimiter fetches;
    private final Supplier<String> callerAddress;
    private final Cache<String, RegisteredClient> cache = Caffeine.newBuilder()
            .expireAfterWrite(CACHE_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();
    private final Cache<String, Boolean> refused = Caffeine.newBuilder()
            .expireAfterWrite(REFUSAL_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();
    private final Cache<String, Boolean> unreachable = Caffeine.newBuilder()
            .expireAfterWrite(UNREACHABLE_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();

    public CimdRegisteredClientRepository(@NonNull RegisteredClientRepository stored, @NonNull CimdClientResolver resolver,
                                          @NonNull RateLimiter fetches, @NonNull Supplier<String> callerAddress) {
        this.stored = stored;
        this.resolver = resolver;
        this.fetches = fetches;
        this.callerAddress = callerAddress;
    }

    @Override
    public void save(@NonNull RegisteredClient registeredClient) {
        stored.save(registeredClient);
    }

    @Override
    public RegisteredClient findById(@NonNull String id) {
        return stored.findById(id);
    }

    @Override
    public RegisteredClient findByClientId(@NonNull String clientId) {
        if (!CimdClientIdUrl.looksLikeUrl(clientId)) {
            return stored.findByClientId(clientId);
        }
        if (CimdClientIdUrl.isTooLong(clientId)) {
            log.warn("A client id longer than {} characters was refused", CimdClientIdUrl.MAX_LENGTH);
            return null;
        }
        if (refused.getIfPresent(clientId) != null) {
            return null;
        }
        if (unreachable.getIfPresent(clientId) != null) {
            return storedStandIn(clientId);
        }
        try {
            return cache.get(clientId, this::resolveAndStore);
        } catch (InvalidCimdDocumentException e) {
            log.warn("A client metadata document was refused: {}", e.getMessage());
            refused.put(clientId, Boolean.TRUE);
            withdraw(clientId);
            return null;
        } catch (CimdDocumentGoneException e) {
            log.warn("A client metadata document is gone, the client is refused: {}", e.getMessage());
            refused.put(clientId, Boolean.TRUE);
            withdraw(clientId);
            return null;
        } catch (CimdBusyException e) {
            log.warn("A client metadata document was not fetched, using the stored client if there is one: {}", e.getMessage());
            return storedStandIn(clientId);
        } catch (CimdFetchException e) {
            log.warn("A client metadata document could not be fetched, using the stored client if there is one: {}", e.getMessage());
            unreachable.put(clientId, Boolean.TRUE);
            return storedStandIn(clientId);
        }
    }

    // The stored copy may stand in only for a client whose document was not last found gone or invalid.
    private RegisteredClient storedStandIn(String clientId) {
        return Optional.ofNullable(stored.findByClientId(clientId))
                .filter(client -> !Boolean.TRUE.equals(client.getClientSettings().getSetting(WITHDRAWN_SETTING)))
                .orElse(null);
    }

    private void withdraw(String clientId) {
        Optional.ofNullable(stored.findByClientId(clientId)).ifPresent(client -> stored.save(RegisteredClient.from(client)
                .clientSettings(ClientSettings.withSettings(client.getClientSettings().getSettings())
                        .setting(WITHDRAWN_SETTING, true)
                        .build())
                .build()));
    }

    private RegisteredClient resolveAndStore(String clientId) {
        String caller = callerAddress.get();
        fetches.acquire(caller, "Too many client metadata documents were asked for from this address");
        RegisteredClient client = resolver.resolve(clientId);
        try {
            stored.save(client);
        } catch (DuplicateKeyException e) {
            log.debug("The client was stored by a concurrent read");
        }
        return client;
    }
}
