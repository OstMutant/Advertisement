package org.ost.integrationtests.support;

import lombok.NonNull;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Deletes rows between tests that share one cached Spring context and one singleton Postgres container. */
public final class TestDataCleaner {

    private static final String UNDEFINED_TABLE_SQLSTATE = "42P01";

    private TestDataCleaner() {
    }

    /** Deletes all rows from each table in the given order, skipping tables that do not exist yet (SQLSTATE 42P01). */
    public static void cleanTables(@NonNull JdbcClient jdbcClient, @NonNull String... tablesInFkOrder) {
        for (String table : tablesInFkOrder) {
            try {
                jdbcClient.sql("DELETE FROM " + table).update();
            } catch (BadSqlGrammarException e) {
                if (!isUndefinedTable(e)) {
                    throw e;
                }
            }
        }
    }

    private static boolean isUndefinedTable(BadSqlGrammarException e) {
        return e.getSQLException() != null && UNDEFINED_TABLE_SQLSTATE.equals(e.getSQLException().getSQLState());
    }

    /** Deletes rows from every known table in one FK-safe order; add new tables here in FK-safe position. */
    public static void cleanAll(@NonNull JdbcClient jdbcClient) {
        cleanTables(jdbcClient,
                "taxon_assignment", "taxon_translation", "taxon",
                "attachment_snapshot", "attachment",
                "audit_log",
                "advertisement",
                "provider_profile",
                "contact_view", "contact_info",
                "promotion_placement",
                "rate_limit_counter",
                "feedback_comment", "feedback_rating",
                "feedback_aggregate", "feedback", "feedback_content",
                "oauth2_refresh_token_use", "oauth2_authorization_consent", "oauth2_authorization", "oauth2_registered_client",
                "api_key",
                "user_external_identity",
                "user_preferences",
                "user_information");
    }
}
