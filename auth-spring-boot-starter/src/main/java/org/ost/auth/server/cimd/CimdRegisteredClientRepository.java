package org.ost.auth.server.cimd;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

import java.time.Duration;

/** Serves clients whose id is a URL from their metadata document (cached, stored on each fresh read, the stored copy standing in only while the document cannot be reached, a refusal remembered for a minute) and every other client from the stored table. */
@Slf4j
public class CimdRegisteredClientRepository implements RegisteredClientRepository {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final Duration REFUSAL_TTL = Duration.ofSeconds(60);
    private static final long CACHE_MAX_SIZE = 10_000;

    private final RegisteredClientRepository stored;
    private final CimdClientResolver resolver;
    private final Cache<String, RegisteredClient> cache = Caffeine.newBuilder()
            .expireAfterWrite(CACHE_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();
    private final Cache<String, Boolean> refused = Caffeine.newBuilder()
            .expireAfterWrite(REFUSAL_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();

    public CimdRegisteredClientRepository(@NonNull RegisteredClientRepository stored, @NonNull CimdClientResolver resolver) {
        this.stored = stored;
        this.resolver = resolver;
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
        if (refused.getIfPresent(clientId) != null) {
            return null;
        }
        try {
            return cache.get(clientId, this::resolveAndStore);
        } catch (InvalidCimdDocumentException e) {
            log.warn("A client metadata document was refused: {}", e.getMessage());
            refused.put(clientId, Boolean.TRUE);
            return null;
        } catch (CimdDocumentGoneException e) {
            log.warn("A client metadata document is gone, the client is refused: {}", e.getMessage());
            refused.put(clientId, Boolean.TRUE);
            return null;
        } catch (CimdFetchException e) {
            log.warn("A client metadata document could not be fetched, using the stored client if there is one: {}", e.getMessage());
            return stored.findByClientId(clientId);
        }
    }

    private RegisteredClient resolveAndStore(String clientId) {
        RegisteredClient client = resolver.resolve(clientId);
        try {
            stored.save(client);
        } catch (DuplicateKeyException e) {
            log.debug("The client was stored by a concurrent read");
        }
        return client;
    }
}
