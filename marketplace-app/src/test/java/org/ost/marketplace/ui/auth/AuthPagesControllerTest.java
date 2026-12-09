package org.ost.marketplace.ui.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.marketplace.config.I18nConfig;
import org.ost.platform.auth.dto.SignInClientDto;
import org.ost.orchestrator.services.SignInClientLookupService;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Renders both sign-in pages through the real templates and message bundles: language, CSRF input, error messages, scopes, where the access goes and the 400 for a request matching no pending authorization. */
class AuthPagesControllerTest {

    private static final String PERSON = "subject-1";

    private MockMvc mvc;
    private SignInClientLookupService lookup;

    @BeforeEach
    void setUp() {
        lookup = mock(SignInClientLookupService.class);
        when(lookup.describe(anyString(), anyString(), anyString())).thenReturn(Optional.empty());
        when(lookup.describe("assistant", "s-1", PERSON))
                .thenReturn(Optional.of(new SignInClientDto("Chat assistant", "app.example.net", null, null)));
        when(lookup.describe("url-client", "s-1", PERSON))
                .thenReturn(Optional.of(new SignInClientDto("Docs client", "app.example.net", "docs.example.com", null)));

        when(lookup.describe("ukrainian-request", "s-1", PERSON))
                .thenReturn(Optional.of(new SignInClientDto("Chat assistant", "app.example.net", null, "uk")));

        StaticApplicationContext context = new StaticApplicationContext();
        SpringResourceTemplateResolver resolver = new SpringResourceTemplateResolver();
        resolver.setApplicationContext(context);
        resolver.setPrefix("classpath:/templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.setTemplateEngineMessageSource(new I18nConfig().messageSource());
        ThymeleafViewResolver views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");

        mvc = MockMvcBuilders.standaloneSetup(new AuthPagesController(lookup))
                .setViewResolvers(views)
                .setLocaleResolver(new AuthPageLocaleResolver())
                .build();
    }

    @Test
    void loginPageRendersInEnglishWithCsrfInput() throws Exception {
        String html = body(page(get("/login")));

        assertThat(html).contains("Sign in", "Email", "Password", "Log In", "name=\"_csrf\"", "value=\"tok\"")
                .contains("action=\"/login\"")
                .doesNotContain("Invalid email or password");
    }

    @Test
    void loginPageRendersInUkrainianForLangParameter() throws Exception {
        String html = body(page(get("/login").param("lang", "uk")));

        assertThat(html).contains("lang=\"uk\"", "Електронна пошта", "Пароль", "Увійти");
    }

    @Test
    void loginPageShowsTheFailureMessages() throws Exception {
        assertThat(body(page(get("/login").param("error", "")))).contains("Invalid email or password");
        assertThat(body(page(get("/login").param("error", "too_many")))).contains("Too many login attempts");
    }

    @Test
    void loginPageFollowsAcceptLanguage() throws Exception {
        String html = body(page(get("/login").header("Accept-Language", "de, uk;q=0.8")));

        assertThat(html).contains("Електронна пошта");
    }

    @Test
    void consentPageListsClientTargetScopesAndBothButtons() throws Exception {
        String html = body(page(consent("assistant").param("scope", "openid marketplace.own")));

        assertThat(html).contains("Chat assistant", "Access will be sent to", "app.example.net", "Sign you in", "Act on your own data",
                        "name=\"scope\"", "value=\"openid\"", "value=\"marketplace.own\"", "name=\"client_id\"",
                        "value=\"assistant\"", "value=\"s-1\"", "name=\"_csrf\"", "action=\"/oauth2/authorize\"", "Allow", "Deny")
                .contains("checked")
                .doesNotContain("client-host");
    }

    @Test
    void consentPageShowsBothHostsForAUrlClient() throws Exception {
        String html = body(page(consent("url-client")));

        assertThat(html).contains("Docs client", "app.example.net", "docs.example.com");
    }

    @Test
    void consentPageRendersInUkrainian() throws Exception {
        String html = body(page(consent("assistant").param("scope", "marketplace.own").param("lang", "uk")));

        assertThat(html).contains("Доступ буде надіслано на", "Дозволити", "Відхилити", "Діяти з вашими даними");
    }

    @Test
    void consentPageFollowsTheLanguageItsSignInRequestAskedFor() throws Exception {
        String html = body(page(consent("ukrainian-request").header("Accept-Language", "en")));

        assertThat(html).contains("lang=\"uk\"", "Дозволити", "Відхилити");
    }

    @Test
    void requestMatchingNoPendingAuthorizationGetsPlainBadRequest() throws Exception {
        refused(consent("nobody"));
        refused(get("/oauth2/consent").principal(() -> PERSON).param("state", "s-1"));
        refused(get("/oauth2/consent").principal(() -> PERSON).param("client_id", "assistant"));
        refused(get("/oauth2/consent").principal(() -> "subject-2").param("client_id", "assistant").param("state", "s-1")
                .param("principal_name", PERSON));
    }

    private static MockHttpServletRequestBuilder consent(String clientId) {
        return get("/oauth2/consent").principal(() -> PERSON).param("client_id", clientId).param("state", "s-1");
    }

    private void refused(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request.requestAttr("_csrf", csrf())).andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.MvcResult page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.requestAttr("_csrf", csrf()).accept(MediaType.TEXT_HTML)).andExpect(status().isOk()).andReturn();
    }

    private static String body(org.springframework.test.web.servlet.MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static DefaultCsrfToken csrf() {
        return new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "tok");
    }
}
