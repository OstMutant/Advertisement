package org.ost.auth.server.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.auth.server.repository.AuthorizationServerCleanupRepository;
import org.ost.platform.core.AuthServerClients;

/** Scheduled removal of stale sign-in server rows: expired authorizations first, then the idle clients and the consents of missing clients (never the site's own client), then used-token records. */
@Slf4j
@RequiredArgsConstructor
public class AuthorizationServerCleanupService {

    private final AuthorizationServerCleanupRepository repository;
    private final AuthServerProperties properties;

    public void cleanup(int retentionDays) {
        int authorizations = repository.deleteExpiredAuthorizations();
        int clients = repository.deleteIdleClients(retentionDays, AuthServerClients.SITE_CLIENT_ID);
        int consents = repository.deleteOrphanConsents();
        int usedTokens = repository.deleteUsedRefreshTokens(properties.refreshTokenTtl().toSeconds());
        log.info("Sign-in server cleanup removed authorizations={}, clients={}, consents={}, usedRefreshTokens={}",
                authorizations, clients, consents, usedTokens);
    }
}
