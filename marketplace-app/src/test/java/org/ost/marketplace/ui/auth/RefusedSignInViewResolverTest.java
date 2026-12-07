package org.ost.marketplace.ui.auth;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the refused-sign-in page answers only a 400 on the authorize endpoint and leaves every other error to the default resolver. */
class RefusedSignInViewResolverTest {

    private final RefusedSignInViewResolver resolver = new RefusedSignInViewResolver();

    @Test
    void refusedAuthorizeRequestGetsTheRefusedPage() {
        ModelAndView view = resolve(HttpStatus.BAD_REQUEST, "/oauth2/authorize");

        assertThat(view.getViewName()).isEqualTo("auth/refused");
        assertThat(view.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(view.getModel()).isEmpty();
    }

    @Test
    void badRequestElsewhereIsLeftToTheDefaultResolver() {
        assertThat(resolve(HttpStatus.BAD_REQUEST, "/api/advertisements")).isNull();
    }

    @Test
    void notFoundOnAuthorizeIsLeftToTheDefaultResolver() {
        assertThat(resolve(HttpStatus.NOT_FOUND, "/oauth2/authorize")).isNull();
    }

    @Test
    void badRequestWithoutErrorUriIsLeftToTheDefaultResolver() {
        assertThat(resolver.resolveErrorView(new MockHttpServletRequest(), HttpStatus.BAD_REQUEST, Map.of())).isNull();
    }

    private ModelAndView resolve(HttpStatus status, String errorUri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, errorUri);
        return resolver.resolveErrorView(request, status, Map.of());
    }
}
