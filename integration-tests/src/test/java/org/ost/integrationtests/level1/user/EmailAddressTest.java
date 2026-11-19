package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.Test;
import org.ost.platform.user.model.EmailAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** An email address is held trimmed and lower-cased, so every spelling of one address is equal. */
class EmailAddressTest {

    @Test
    void value_isTrimmedAndLowerCased() {
        assertThat(new EmailAddress("  Mixed.Case@Example.COM ").value()).isEqualTo("mixed.case@example.com");
    }

    @Test
    void twoSpellingsOfOneAddress_areEqual() {
        assertThat(new EmailAddress("USER@example.com")).isEqualTo(new EmailAddress(" user@Example.com"));
    }

    @Test
    void nullValue_isRefused() {
        assertThatThrownBy(() -> new EmailAddress(null)).isInstanceOf(NullPointerException.class);
    }
}
