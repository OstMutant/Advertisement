package org.ost.marketplace.ui.auth;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the refused-sign-in page answers only a 400 on the authorize endpoint and leaves every other error to the default resolver. */
@ExtendWith(OutputCaptureExtension.class)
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

    @Test
    void refusedClientIdWithControlCharactersIsLoggedOnOneLine(CapturedOutput output) {
        refuse("evil\r\nFORGED line" + (char) 0x2028 + "next\tend");

        assertThat(output).contains("client_id evil__FORGED line_next_end)");
    }

    @Test
    void refusedClientIdThatIsTooLongIsCutInTheLog(CapturedOutput output) {
        refuse("a".repeat(300));

        assertThat(output).contains("client_id " + "a".repeat(200) + ")").doesNotContain("a".repeat(201));
    }

    @Test
    void refusedRequestWithoutClientIdIsLogged(CapturedOutput output) {
        refuse(null);

        assertThat(output).contains("client_id null)");
    }

    private void refuse(String clientId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/oauth2/authorize");
        if (clientId != null) {
            request.setParameter("client_id", clientId);
        }
        resolver.resolveErrorView(request, HttpStatus.BAD_REQUEST, Map.of());
    }

    private ModelAndView resolve(HttpStatus status, String errorUri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, errorUri);
        return resolver.resolveErrorView(request, status, Map.of());
    }
}
