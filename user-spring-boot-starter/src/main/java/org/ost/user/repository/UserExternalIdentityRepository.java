package org.ost.user.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JdbcClient-backed queries for {@code user_external_identity}; no entity class, this table is accessed via raw SQL only. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class UserExternalIdentityRepository {

    private final JdbcClient jdbcClient;

    /** The account behind an issuer's subject, empty when the pair is unknown or the account is deleted. */
    public Optional<Long> findActorId(@NonNull String issuer, @NonNull String subject) {
        return jdbcClient.sql("""
                        SELECT i.actor_id FROM user_external_identity i
                        JOIN user_information u ON u.id = i.actor_id
                        WHERE i.issuer = :issuer AND i.subject = :subject AND u.deleted_at IS NULL
                        """)
                .paramSource(new MapSqlParameterSource()
                        .addValue("issuer",  issuer)
                        .addValue("subject", subject))
                .query(Long.class)
                .optional();
    }

    public Optional<String> findSubject(@NonNull String issuer, @NonNull Long actorId) {
        return jdbcClient.sql("SELECT subject FROM user_external_identity WHERE issuer = :issuer AND actor_id = :actorId")
                .paramSource(new MapSqlParameterSource()
                        .addValue("issuer",  issuer)
                        .addValue("actorId", actorId))
                .query(String.class)
                .optional();
    }

    public void insert(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId) {
        jdbcClient.sql("INSERT INTO user_external_identity (issuer, subject, actor_id) VALUES (:issuer, :subject, :actorId)")
                .paramSource(new MapSqlParameterSource()
                        .addValue("issuer",  issuer)
                        .addValue("subject", subject)
                        .addValue("actorId", actorId))
                .update();
    }

    /** Inserts the row unless the account already has one for this issuer. */
    public void insertIfAbsent(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId) {
        jdbcClient.sql("""
                        INSERT INTO user_external_identity (issuer, subject, actor_id) VALUES (:issuer, :subject, :actorId)
                        ON CONFLICT (issuer, actor_id) DO NOTHING
                        """)
                .paramSource(new MapSqlParameterSource()
                        .addValue("issuer",  issuer)
                        .addValue("subject", subject)
                        .addValue("actorId", actorId))
                .update();
    }

    public void deleteByActorId(@NonNull Long actorId) {
        jdbcClient.sql("DELETE FROM user_external_identity WHERE actor_id = :actorId")
                .paramSource(new MapSqlParameterSource("actorId", actorId))
                .update();
    }
}
