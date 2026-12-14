package org.ost.restapi.config;

import org.junit.jupiter.api.Test;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import static org.assertj.core.api.Assertions.assertThat;

/** Which callers {@link DelegatedWriteAuthorizationManager} lets write, and which its pass-refusing rule admits. */
class DelegatedWriteAuthorizationManagerTest {

    private static final String PASS = CredentialScopeHook.DELEGATED_PASS_AUTHORITY;
    private static final RequestAuthorizationContext CONTEXT = new RequestAuthorizationContext(new MockHttpServletRequest());

    private final DelegatedWriteAuthorizationManager writes = new DelegatedWriteAuthorizationManager();

    @Test
    void write_isAllowedToANonPassCallerAndToAPassWithTheOwnContentScope() {
        assertThat(mayWrite(caller())).isTrue();
        assertThat(mayWrite(caller(PASS, "SCOPE_marketplace.own"))).isTrue();
    }

    @Test
    void write_isRefusedToAPassWithoutTheScope_andToAnonymous() {
        assertThat(mayWrite(caller(PASS))).isFalse();
        assertThat(mayWrite(caller(PASS, "SCOPE_openid"))).isFalse();
        assertThat(mayWrite(anonymous())).isFalse();
    }

    @Test
    void passRefusingRule_admitsOnlyAuthenticatedNonPassCallers() {
        assertThat(admitted(caller())).isTrue();
        assertThat(admitted(caller(PASS, "SCOPE_marketplace.own"))).isFalse();
        assertThat(admitted(anonymous())).isFalse();
    }

    private boolean mayWrite(Authentication caller) {
        return writes.authorize(() -> caller, CONTEXT).isGranted();
    }

    private static boolean admitted(Authentication caller) {
        return DelegatedWriteAuthorizationManager.refusingDelegatedPasses().authorize(() -> caller, CONTEXT).isGranted();
    }

    private static Authentication caller(String... authorities) {
        return new TestingAuthenticationToken("42", null, authorities);
    }

    private static Authentication anonymous() {
        return new AnonymousAuthenticationToken("key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
    }
}
