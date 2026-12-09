package org.ost.marketplace.ui.auth;

import jakarta.servlet.http.HttpServletRequest;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.SignInClientLookupService;
import org.ost.platform.auth.dto.SignInClientDto;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.AuthServerScopes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Serves the login page and the consent page of the sign-in server; the consent page shows who asks and what for, and refuses a request that matches no pending authorization of the signed-in person with a plain 400 page. */
@Controller
@RequiredArgsConstructor
@ConditionalOnSignInPages
public class AuthPagesController {

    private static final String OPENID_SCOPE = "openid";

    private final SignInClientLookupService clients;

    /** A requested scope with the message key that words it. */
    public record ScopeView(String name, String messageKey) {
    }

    @GetMapping(AuthServerAddresses.LOGIN_PAGE)
    public String login(@NonNull Model model, @RequestParam(required = false) String error) {
        model.addAttribute("failed", "".equals(error));
        model.addAttribute("tooManyAttempts", "too_many".equals(error));
        return "auth/login";
    }

    @GetMapping(AuthServerAddresses.CONSENT_PAGE)
    public ModelAndView consent(@RequestParam(name = "client_id", required = false) String clientId,
                                @RequestParam(required = false) String scope,
                                @RequestParam(required = false) String state,
                                @NonNull Principal principal,
                                @NonNull HttpServletRequest request) {
        Optional<SignInClientDto> client = Optional.ofNullable(clientId).filter(id -> !id.isBlank())
                .flatMap(id -> Optional.ofNullable(state).filter(value -> !value.isBlank())
                        .flatMap(value -> clients.describe(id, value, principal.getName())));
        if (client.isEmpty()) {
            ModelAndView refused = new ModelAndView("auth/unknown-client");
            refused.setStatus(HttpStatus.BAD_REQUEST);
            return refused;
        }
        request.setAttribute(AuthPageLocaleResolver.REQUESTED_LANGUAGES, client.get().uiLocales());
        ModelAndView page = new ModelAndView("auth/consent");
        page.addObject("clientId", clientId);
        page.addObject("clientName", client.get().name());
        page.addObject("redirectTarget", client.get().redirectTarget());
        page.addObject("clientHost", client.get().clientHost());
        page.addObject("state", state);
        page.addObject("scopes", scopesOf(scope));
        return page;
    }

    private static List<ScopeView> scopesOf(String scope) {
        if (scope == null) {
            return List.of();
        }
        return Arrays.stream(scope.trim().split("\\s+")).filter(name -> !name.isEmpty())
                .map(name -> new ScopeView(name, messageKeyOf(name))).toList();
    }

    private static String messageKeyOf(String scope) {
        return switch (scope) {
            case OPENID_SCOPE -> "auth.consent.scope.openid";
            case AuthServerScopes.OWN_CONTENT -> "auth.consent.scope.marketplace.own";
            default -> "auth.consent.scope.other";
        };
    }
}
