package org.ost.auth.server.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.auth.server.repository.AuthorizationServerCleanupRepository;

/** Scheduled removal of stale sign-in server rows: expired authorizations first, then the clients and consents they leave idle, then used-token records. */
@Slf4j
@RequiredArgsConstructor
public class AuthorizationServerCleanupService {

    private final AuthorizationServerCleanupRepository repository;
    private final AuthServerProperties properties;

    public void cleanup(int retentionDays) {
        int authorizations = repository.deleteExpiredAuthorizations();
        int clients = repository.deleteIdleClients(retentionDays);
        int consents = repository.deleteOrphanConsents();
        int usedTokens = repository.deleteUsedRefreshTokens(properties.refreshTokenTtl().toSeconds());
        log.info("Sign-in server cleanup removed authorizations={}, clients={}, consents={}, usedRefreshTokens={}",
                authorizations, clients, consents, usedTokens);
    }
}
