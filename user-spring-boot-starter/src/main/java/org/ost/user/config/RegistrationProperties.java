package org.ost.user.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.Map;

/** Registration settings under marketplace.registration; bootstrapAdminEmail and bootstrapAdminPasswordHash (a bcrypt hash, set together or not at all) name the administrator the user changelog creates once on an empty database; maxPerHour caps successful registrations per client address per hour. */
@Validated
@ConfigurationProperties(prefix = "marketplace.registration")
public record RegistrationProperties(
        @DefaultValue("")   String bootstrapAdminEmail,
        @DefaultValue("")   @Pattern(regexp = "|\\$2[aby]\\$\\d{2}\\$[./0-9A-Za-z]{53}", message = "must be a bcrypt hash") String bootstrapAdminPasswordHash,
        @DefaultValue("10") int    maxPerHour
) {

    /** The parameters of the one-time administrator changeset, the address normalized as accounts store it; empty, so the changeset is skipped, when no administrator is configured. */
    public Map<String, String> bootstrapAdministratorChangeLogParameters() {
        if (bootstrapAdminEmail.isBlank()) {
            return Map.of();
        }
        return Map.of("bootstrapAdminEmail", new EmailAddress(bootstrapAdminEmail).value(),
                "bootstrapAdminPasswordHash", bootstrapAdminPasswordHash);
    }

    @AssertTrue(message = "bootstrap-admin-email and bootstrap-admin-password-hash must be set together")
    boolean isBootstrapAdministratorComplete() {
        return bootstrapAdminEmail.isBlank() == bootstrapAdminPasswordHash.isBlank();
    }
}
