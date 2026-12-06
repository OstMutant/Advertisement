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

/** Renders both sign-in pages through the real templates and message bundles: language, CSRF input, error messages, scopes and the 400 for an unknown client. */
class AuthPagesControllerTest {

    private MockMvc mvc;
    private SignInClientLookupService lookup;

    @BeforeEach
    void setUp() {
        lookup = mock(SignInClientLookupService.class);
        when(lookup.describe(anyString())).thenReturn(Optional.empty());
        when(lookup.describe("assistant")).thenReturn(Optional.of(new SignInClientDto("Chat assistant", "assistant.example.org")));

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
    void consentPageListsClientHostScopesAndBothButtons() throws Exception {
        String html = body(page(get("/oauth2/consent").param("client_id", "assistant")
                .param("scope", "openid marketplace.own").param("state", "s-1")));

        assertThat(html).contains("Chat assistant", "assistant.example.org", "Sign you in", "Act on your own data",
                        "name=\"scope\"", "value=\"openid\"", "value=\"marketplace.own\"", "name=\"client_id\"",
                        "value=\"assistant\"", "value=\"s-1\"", "name=\"_csrf\"", "action=\"/oauth2/authorize\"", "Allow", "Deny")
                .contains("checked");
    }

    @Test
    void consentPageRendersInUkrainian() throws Exception {
        String html = body(page(get("/oauth2/consent").param("client_id", "assistant")
                .param("scope", "marketplace.own").param("lang", "uk")));

        assertThat(html).contains("Дозволити", "Відхилити", "Діяти з вашими даними");
    }

    @Test
    void unknownClientGetsPlainBadRequest() throws Exception {
        mvc.perform(get("/oauth2/consent").param("client_id", "nobody").requestAttr("_csrf", csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/oauth2/consent").requestAttr("_csrf", csrf())).andExpect(status().isBadRequest());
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
