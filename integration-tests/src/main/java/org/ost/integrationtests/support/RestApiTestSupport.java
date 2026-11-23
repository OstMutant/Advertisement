package org.ost.integrationtests.support;

import java.util.Optional;
import org.ost.orchestrator.spi.CurrentUserHook;
import org.ost.orchestrator.spi.SessionActorHook;
import org.ost.orchestrator.spi.SettingsChangeHook;
import org.ost.orchestrator.spi.UiLabelHook;
import org.ost.orchestrator.spi.UiLocaleHook;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.user.dto.UserDto;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Shared Level 3 wiring: stand-ins for the marketplace-app forwarder hooks (the real ones are covered by marketplace-app unit tests and the end-to-end suite), plus a singleton {@link AuditorAware} reading the resolved bearer-key principal from the security context. */
@TestConfiguration
public class RestApiTestSupport {

    // @CreatedBy/@LastModifiedBy read this per insert -- mirrors marketplace-app's JdbcAuditingConfig, off the resolved bearer-key principal instead of a Vaadin session.
    @Bean
    public AuditorAware<Long> auditorAware() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return auth != null && auth.getPrincipal() instanceof Long id ? Optional.of(id) : Optional.empty();
        };
    }

    @Bean
    public SessionActorHook sessionActorHook() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return auth != null && auth.getPrincipal() instanceof Long id ? Optional.of(id) : Optional.empty();
        };
    }

    @Bean
    public UiLocaleHook uiLocaleHook() {
        return Optional::empty;
    }

    @Bean
    public CurrentUserHook currentUserHook() {
        return new CurrentUserHook() {
            @Override
            public Optional<UserDto> getCurrentUser() {
                return Optional.empty();
            }

            @Override
            public Optional<String> getCurrentUserLocale() {
                return Optional.empty();
            }
        };
    }

    @Bean
    public SettingsChangeHook settingsChangeHook() {
        return (userId, settings) -> { };
    }

    @Bean
    public UiLabelHook uiLabelHook() {
        return new UiLabelHook() {
            @Override
            public String translateActorDeletedSuffix(String actorName) {
                return actorName;
            }

            @Override
            public String labelFor(AdKind kind) {
                return kind.name();
            }

            @Override
            public String noMediaPlaceholder() {
                return "";
            }
        };
    }
}
