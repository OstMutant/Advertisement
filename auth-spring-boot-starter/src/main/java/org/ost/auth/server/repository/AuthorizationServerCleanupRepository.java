package org.ost.auth.server.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JdbcClient-backed deletes of the sign-in server tables' stale rows; each returns how many rows it removed. */
@RequiredArgsConstructor
public class AuthorizationServerCleanupRepository {

    private final JdbcClient jdbcClient;

    /** Removes authorizations whose latest token expired, or that never got a token and are over a day old. */
    public int deleteExpiredAuthorizations() {
        return jdbcClient.sql("""
                DELETE FROM oauth2_authorization
                WHERE COALESCE(
                        GREATEST(authorization_code_expires_at, access_token_expires_at, oidc_id_token_expires_at,
                                 refresh_token_expires_at, user_code_expires_at, device_code_expires_at),
                        created_at + INTERVAL '1 day') < NOW()
                """).update();
    }

    /** Removes clients issued before the retention window that no authorization refers to, except the kept one. */
    public int deleteIdleClients(int retentionDays, @NonNull String keptClientId) {
        return jdbcClient.sql("""
                DELETE FROM oauth2_registered_client c
                WHERE c.client_id_issued_at < NOW() - CAST(:retentionDays AS integer) * INTERVAL '1 day'
                  AND c.id <> :keptClientId
                  AND NOT EXISTS (SELECT 1 FROM oauth2_authorization a WHERE a.registered_client_id = c.id)
                """).param("retentionDays", retentionDays).param("keptClientId", keptClientId).update();
    }

    /** Removes consents whose client no longer exists. */
    public int deleteOrphanConsents() {
        return jdbcClient.sql("""
                DELETE FROM oauth2_authorization_consent k
                WHERE NOT EXISTS (SELECT 1 FROM oauth2_registered_client c WHERE c.id = k.registered_client_id)
                """).update();
    }

    /** Removes used-token records older than the refresh token lifetime, after which the token cannot be presented anyway. */
    public int deleteUsedRefreshTokens(long refreshTokenTtlSeconds) {
        return jdbcClient.sql("""
                DELETE FROM oauth2_refresh_token_use
                WHERE used_at < NOW() - CAST(:ttlSeconds AS double precision) * INTERVAL '1 second'
                """).param("ttlSeconds", refreshTokenTtlSeconds).update();
    }
}
