package org.ost.counter.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;

/** Bespoke {@code JdbcClient} statements for {@code rate_limit_counter}; there is no trivial save or find, so no {@code CrudRepository}. */
@Repository
@RequiredArgsConstructor
@SuppressWarnings("java:S1192")
public class CounterRepository {

    private static final double MILLIS_PER_SECOND = 1000.0;

    private static final String UPSERT = """
            INSERT INTO rate_limit_counter (limiter_name, key_hash, attempts, expires_at)
            VALUES (:name, :keyHash, 1, now() + make_interval(secs => :windowSeconds))
            ON CONFLICT (limiter_name, key_hash) DO UPDATE SET
                attempts = CASE WHEN rate_limit_counter.expires_at <= now() THEN 1 ELSE rate_limit_counter.attempts + 1 END,
                expires_at = CASE WHEN rate_limit_counter.expires_at <= now()
                                  THEN now() + make_interval(secs => :windowSeconds) ELSE rate_limit_counter.expires_at END
            """;

    private final JdbcClient jdbcClient;

    public int count(@NonNull String name, @NonNull String keyHash) {
        return jdbcClient.sql("""
                        SELECT attempts FROM rate_limit_counter
                        WHERE limiter_name = :name AND key_hash = :keyHash AND expires_at > now()
                        """)
                .param("name", name)
                .param("keyHash", keyHash)
                .query(Integer.class)
                .optional()
                .orElse(0);
    }

    /** Adds one in a single statement while the count is below the maximum or the window is over; a concurrent call waits on the row and reads the committed count; true when a row was added or changed. */
    public boolean tryIncrement(@NonNull String name, @NonNull String keyHash, @NonNull Duration window, int maximum) {
        return jdbcClient.sql(UPSERT + " WHERE rate_limit_counter.expires_at <= now() OR rate_limit_counter.attempts < :maximum")
                .param("name", name)
                .param("keyHash", keyHash)
                .param("windowSeconds", seconds(window))
                .param("maximum", maximum)
                .update() == 1;
    }

    public int increment(@NonNull String name, @NonNull String keyHash, @NonNull Duration window) {
        return jdbcClient.sql(UPSERT + " RETURNING attempts")
                .param("name", name)
                .param("keyHash", keyHash)
                .param("windowSeconds", seconds(window))
                .query(Integer.class)
                .single();
    }

    public void clear(@NonNull String name, @NonNull String keyHash) {
        jdbcClient.sql("DELETE FROM rate_limit_counter WHERE limiter_name = :name AND key_hash = :keyHash")
                .param("name", name)
                .param("keyHash", keyHash)
                .update();
    }

    public int deleteExpired() {
        return jdbcClient.sql("DELETE FROM rate_limit_counter WHERE expires_at <= now()").update();
    }

    private static double seconds(Duration window) {
        return window.toMillis() / MILLIS_PER_SECOND;
    }
}
