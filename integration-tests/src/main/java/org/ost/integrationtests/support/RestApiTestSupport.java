package org.ost.integrationtests.support;

import java.util.Optional;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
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
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;

/** Shared Level 3 wiring: stand-ins for the marketplace-app forwarder hooks (the real ones are covered by marketplace-app unit tests and the end-to-end suite), plus a singleton {@link AuditorAware} reading the actor id the current authentication names. */
@TestConfiguration
public class RestApiTestSupport {

    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    // @CreatedBy/@LastModifiedBy read this per insert -- mirrors marketplace-app's JdbcAuditingConfig.
    @Bean
    public AuditorAware<Long> auditorAware() {
        return RestApiTestSupport::currentActorId;
    }

    @Bean
    public SessionActorHook sessionActorHook() {
        return RestApiTestSupport::currentActorId;
    }

    private static Optional<Long> currentActorId() {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .filter(TRUST_RESOLVER::isAuthenticated)
                .map(authentication -> Long.valueOf(authentication.getName()));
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
    public CurrentUserChangeHook currentUserChangeHook() {
        return userId -> { };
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
