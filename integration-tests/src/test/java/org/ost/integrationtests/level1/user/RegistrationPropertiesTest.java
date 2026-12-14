package org.ost.integrationtests.level1.user;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.ost.user.config.RegistrationProperties;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the bootstrap administrator settings: set together or not at all, the hash is a bcrypt hash, and the changelog parameters carry the normalized address. */
class RegistrationPropertiesTest {

    private static final String BCRYPT_HASH = "$2b$10$" + "a".repeat(53);

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void nothingConfigured_isValidAndHasNoChangelogParameters() {
        RegistrationProperties properties = new RegistrationProperties("", "", 10);

        assertThat(validator.validate(properties)).isEmpty();
        assertThat(properties.bootstrapAdministratorChangeLogParameters()).isEmpty();
    }

    @Test
    void addressAndBcryptHash_areValidAndGiveTheNormalizedAddressToTheChangelog() {
        RegistrationProperties properties = new RegistrationProperties(" Boss@Example.COM ", BCRYPT_HASH, 10);

        assertThat(validator.validate(properties)).isEmpty();
        assertThat(properties.bootstrapAdministratorChangeLogParameters())
                .isEqualTo(Map.of("bootstrapAdminEmail", "boss@example.com", "bootstrapAdminPasswordHash", BCRYPT_HASH));
    }

    @Test
    void addressWithoutHash_isInvalid() {
        assertThat(validator.validate(new RegistrationProperties("boss@example.com", "", 10))).hasSize(1);
    }

    @Test
    void hashWithoutAddress_isInvalid() {
        assertThat(validator.validate(new RegistrationProperties("", BCRYPT_HASH, 10))).hasSize(1);
    }

    @Test
    void hashThatIsNotBcrypt_isInvalid() {
        assertThat(validator.validate(new RegistrationProperties("boss@example.com", "plain-text-password", 10))).isNotEmpty();
    }
}
