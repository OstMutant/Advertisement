package org.ost.integrationtests.level1.query;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies how Postgres binds the last instant of a day: nanoseconds round up to the next midnight, microseconds stay in the day (why the date filters end a day at microsecond precision). */
class EndOfDayBindTest extends AbstractPostgresIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 18);

    private static Instant boundAndReadBack(Instant value) throws Exception {
        try (Connection connection = POSTGRES.createConnection("");
             PreparedStatement statement = connection.prepareStatement("SELECT CAST(? AS TIMESTAMP WITH TIME ZONE)")) {
            statement.setTimestamp(1, Timestamp.from(value));
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).isTrue();
                return resultSet.getTimestamp(1).toInstant();
            }
        }
    }

    @Test
    void theEndOfTheDayWithNanosecondsRoundsUpToTheNextMidnight() throws Exception {
        Instant endOfDay = DAY.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);

        assertThat(boundAndReadBack(endOfDay)).isEqualTo(DAY.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    @Test
    void theEndOfTheDayAtMicrosecondPrecisionStaysInThatDay() throws Exception {
        Instant endOfDay = DAY.atTime(LocalTime.of(23, 59, 59, 999_999_000)).toInstant(ZoneOffset.UTC);

        assertThat(boundAndReadBack(endOfDay)).isBefore(DAY.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
    }
}
