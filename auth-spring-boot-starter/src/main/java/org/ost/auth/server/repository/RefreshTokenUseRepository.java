package org.ost.auth.server.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

/** JdbcClient-backed access to {@code oauth2_refresh_token_use}, the record of refresh tokens that were already exchanged. */
@RequiredArgsConstructor
public class RefreshTokenUseRepository {

    private final JdbcClient jdbcClient;

    /** Returns the authorization a used token belonged to, empty when the token was never used. */
    public Optional<String> findAuthorizationId(@NonNull String tokenHash) {
        return jdbcClient.sql("SELECT authorization_id FROM oauth2_refresh_token_use WHERE token_hash = :tokenHash")
                .param("tokenHash", tokenHash)
                .query(String.class)
                .optional();
    }

    /** Marks the token used; false means it was already used, which makes this a reuse. */
    public boolean claim(@NonNull String tokenHash, @NonNull String authorizationId) {
        return jdbcClient.sql("INSERT INTO oauth2_refresh_token_use(token_hash, authorization_id) VALUES (:tokenHash, :authorizationId) ON CONFLICT DO NOTHING")
                .param("tokenHash", tokenHash)
                .param("authorizationId", authorizationId)
                .update() == 1;
    }
}
