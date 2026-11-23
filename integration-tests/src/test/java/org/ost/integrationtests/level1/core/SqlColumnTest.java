package org.ost.integrationtests.level1.core;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.ost.platform.core.model.SqlColumn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A column reference is written as {@code alias.column}, and only lower-case identifiers are accepted for either part. */
class SqlColumnTest {

    @Test
    void sql_joinsAliasAndColumnWithADot() {
        assertThat(new SqlColumn("a", "created_at").sql()).isEqualTo("a.created_at");
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "1a", "a b", "a;drop", "a.b", ""})
    void constructor_refusesAnAliasThatIsNotALowerCaseIdentifier(String alias) {
        assertThatThrownBy(() -> new SqlColumn(alias, "id")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("alias");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Id", "id-x", "id;", "ID"})
    void constructor_refusesAColumnThatIsNotALowerCaseIdentifier(String column) {
        assertThatThrownBy(() -> new SqlColumn("a", column)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("column");
    }
}
