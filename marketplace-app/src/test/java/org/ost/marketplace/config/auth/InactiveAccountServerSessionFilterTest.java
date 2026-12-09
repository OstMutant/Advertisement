package org.ost.marketplace.config.auth;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.AuthServerSessionKeys;
import org.ost.platform.user.dto.UserDto;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Checks which sign-in server sessions are forgotten and where the filter is registered. */
@ExtendWith(MockitoExtension.class)
class InactiveAccountServerSessionFilterTest {

    private static final String ISSUER = "https://id.example.com";
    private static final String SUBJECT = "subject-1";

    @Mock private ActorIdentityService identities;
    @Mock private ActorLookupService actors;

    @Test
    void deletedAccount_isForgottenAndTheRequestGoesOn() throws Exception {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.empty());
        MockHttpSession session = signedIn();

        MockFilterChain chain = filter(session);

        assertThat(session.getAttribute(AuthServerSessionKeys.CONTEXT_KEY)).isNull();
        assertThat(session.isInvalid()).isFalse();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void linkedButInactiveAccount_isForgotten() throws Exception {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.of(7L));
        when(actors.findActiveById(7L)).thenReturn(Optional.empty());
        MockHttpSession session = signedIn();

        filter(session);

        assertThat(session.getAttribute(AuthServerSessionKeys.CONTEXT_KEY)).isNull();
    }

    @Test
    void activeAccount_staysSignedIn() throws Exception {
        when(identities.findActorId(ISSUER, SUBJECT)).thenReturn(Optional.of(7L));
        when(actors.findActiveById(7L)).thenReturn(Optional.of(mock(UserDto.class)));
        MockHttpSession session = signedIn();

        filter(session);

        assertThat(session.getAttribute(AuthServerSessionKeys.CONTEXT_KEY)).isNotNull();
    }

    @Test
    void requestWithoutASession_looksNothingUpAndCreatesNone() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        new InactiveAccountServerSessionFilter(identities, actors, ISSUER)
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(request.getSession(false)).isNull();
        verifyNoInteractions(identities, actors);
    }

    @Test
    void isRegisteredForTheAuthorizationAndConsentAddressesOnly() {
        FilterRegistrationBean<? extends Filter> registration = new AuthServerLoginConfig()
                .inactiveAccountServerSessionFilter(identities, actors,
                        new SiteLoginProperties(ISSUER, null, new SiteLoginProperties.SiteClient("secret", ISSUER + "/login/oauth2/code/site")));

        assertThat(registration.getUrlPatterns()).containsExactly(AuthServerAddresses.AUTHORIZE, AuthServerAddresses.CONSENT_PAGE);
    }

    private static MockHttpSession signedIn() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthServerSessionKeys.CONTEXT_KEY, new SecurityContextImpl(new TestingAuthenticationToken(SUBJECT, null)));
        return session;
    }

    private MockFilterChain filter(MockHttpSession session) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        MockFilterChain chain = new MockFilterChain();
        new InactiveAccountServerSessionFilter(identities, actors, ISSUER).doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }
}
