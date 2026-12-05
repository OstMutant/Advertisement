package org.ost.marketplace.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.services.auth.AuthService;
import org.ost.marketplace.services.auth.LoginAttemptLimiter;
import org.ost.platform.user.dto.UserDto;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link InactiveAccountSessionFilter} ends only the session of a signed-in account that is no longer active, and always passes the request on. */
@ExtendWith(MockitoExtension.class)
class InactiveAccountSessionFilterTest {

    private static final Long ACTOR_ID = 42L;

    @Mock private AuthContextService authContextService;

    private final MockHttpSession session = new MockHttpSession();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void visitor_keepsTheSession_withoutAnAccountRead() throws Exception {
        when(authContextService.getCurrentActorId()).thenReturn(Optional.empty());

        filter();

        assertThat(session.isInvalid()).isFalse();
        assertThat(chain.getRequest()).isSameAs(request);
        verify(authContextService, never()).getCurrentUser();
    }

    @Test
    void activeAccount_keepsTheSessionAndTheAuthentication() throws Exception {
        signIn();
        when(authContextService.getCurrentActorId()).thenReturn(Optional.of(ACTOR_ID));
        when(authContextService.getCurrentUser()).thenReturn(Optional.of(mock(UserDto.class)));

        filter();

        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void accountNoLongerActive_endsTheSessionAndPassesTheRequestOnAsAVisitor() throws Exception {
        signIn();
        when(authContextService.getCurrentActorId()).thenReturn(Optional.of(ACTOR_ID));
        when(authContextService.getCurrentUser()).thenReturn(Optional.empty());

        filter();

        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void strategyInstalledAfterTheFilterWasBuilt_isTheOneCleared() throws Exception {
        InactiveAccountSessionFilter filter = newFilter();
        SecurityContextHolderStrategy original = SecurityContextHolder.getContextHolderStrategy();
        SecurityContextHolder.setContextHolderStrategy(new SingleContextStrategy());
        try {
            signIn();
            when(authContextService.getCurrentActorId()).thenReturn(Optional.of(ACTOR_ID));
            when(authContextService.getCurrentUser()).thenReturn(Optional.empty());

            run(filter);

            assertThat(session.isInvalid()).isTrue();
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        } finally {
            SecurityContextHolder.setContextHolderStrategy(original);
        }
    }

    private void signIn() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(String.valueOf(ACTOR_ID), null, List.of()));
    }

    private void filter() throws Exception {
        run(newFilter());
    }

    private InactiveAccountSessionFilter newFilter() {
        return new InactiveAccountSessionFilter(authContextService,
                new AuthService(mock(AuthenticationManager.class), mock(SecurityContextRepository.class), request, response,
                        new LoginAttemptLimiter()));
    }

    private void run(InactiveAccountSessionFilter filter) throws Exception {
        request.setSession(session);
        filter.doFilter(request, response, chain);
    }

    /** Holds one context, standing for a strategy another library installs. */
    private static final class SingleContextStrategy implements SecurityContextHolderStrategy {

        private final AtomicReference<SecurityContext> context = new AtomicReference<>(new SecurityContextImpl());

        @Override
        public void clearContext() {
            context.set(new SecurityContextImpl());
        }

        @Override
        public SecurityContext getContext() {
            return context.get();
        }

        @Override
        public void setContext(SecurityContext newContext) {
            context.set(newContext);
        }

        @Override
        public SecurityContext createEmptyContext() {
            return new SecurityContextImpl();
        }
    }
}
