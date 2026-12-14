package org.ost.integrationtests.level3.auth;

import org.ost.attachment.services.StorageService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.ost.integrationtests.support.RestApiTestAutoConfig;
import org.ost.integrationtests.support.RestApiTestStack;
import org.ost.orchestrator.services.ActorIdentityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import software.amazon.awssdk.services.s3.S3Client;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.CookieManager;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The context every sign-in server scenario runs in: a real embedded server on a chosen port, the issuer at that address, a development signing key, and the plain HTTP helpers the flows are driven with. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(
        classes = {RestApiTestStack.class, TestLoginChain.class},
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "marketplace.registration.max-per-hour=100000",
                "marketplace.auth.server.enabled=true",
                "marketplace.auth.signing-key-id=scenario-key",
                "marketplace.auth.cimd.allow-loopback=true",
                "marketplace.auth.site-client.secret=scenario-site-secret",
                "marketplace.auth.site-client.redirect-uri=https://site.example.com/login/oauth2/code/site"
        })
@RestApiTestAutoConfig
@ImportAutoConfiguration(TomcatServletWebServerAutoConfiguration.class)
abstract class AbstractAuthorizationServerTest extends AbstractPostgresIntegrationTest {

    static final int PORT = freePort();
    static final String BASE = "http://localhost:" + PORT;
    static final String SIGNING_KEY = AuthServerTestFixtures.generateSigningKey();
    static final String REDIRECT_URI = "https://client.example.com/callback";
    static final String SCOPE = "marketplace.own";
    static final String API = BASE + "/api";
    static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();

    @MockitoBean S3Client s3Client;
    @MockitoBean StorageService storageService;

    @Autowired JdbcClient jdbcClient;
    @Autowired ActorIdentityService actorIdentityService;

    HttpClient http;
    long userId;
    String subject;

    @DynamicPropertySource
    static void serverSettings(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("marketplace.auth.issuer", () -> BASE);
        registry.add("marketplace.auth.signing-key", () -> SIGNING_KEY);
    }

    /** Opens a fresh cookie jar; redirects are never followed so a test sees each one. */
    void openCookieJar() {
        http = HttpClient.newBuilder().cookieHandler(new CookieManager()).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    /** Opens a fresh cookie jar, registers a user over the REST API and fixes the subject the sign-in server knows that user by. */
    void registerTheUser() throws Exception {
        openCookieJar();
        JsonNode user = MAPPER.readTree(postJson(BASE + "/api/users", """
                {"name":"Scenario User","email":"scenario-%d@example.com","password":"password123"}"""
                .formatted(System.nanoTime())).body());
        userId = user.path("id").asLong();
        subject = actorIdentityService.subjectFor(BASE, userId);
    }

    String registerClient() throws Exception {
        return MAPPER.readTree(postJson(BASE + "/oauth2/register", registrationBody(SCOPE)).body()).path("client_id").asString();
    }

    static String registrationBody(String scope) {
        return """
                {"client_name":"Scenario client","redirect_uris":["%s"],"token_endpoint_auth_method":"none",
                 "grant_types":["authorization_code","refresh_token"],"response_types":["code"],"scope":"%s"}"""
                .formatted(REDIRECT_URI, scope);
    }

    static String urlClientDocument(String clientIdInTheDocument) {
        return """
                {"client_id":"%s","client_name":"Url client","redirect_uris":["%s"],"token_endpoint_auth_method":"none",
                 "grant_types":["authorization_code","refresh_token"],"scope":"%s"}"""
                .formatted(clientIdInTheDocument, REDIRECT_URI, SCOPE);
    }

    void login() throws Exception {
        assertThat(get(BASE + "/test-login?subject=" + encode(subject)).statusCode()).isEqualTo(200);
    }

    JsonNode authorizeAndExchange(String clientId, String resource) throws Exception {
        Pkce pkce = pkce();
        HttpResponse<String> consentRedirect = get(authorizeUrl(clientId, pkce.challenge(), resource));
        assertThat(consentRedirect.statusCode()).isEqualTo(302);
        String consentLocation = consentRedirect.headers().firstValue("Location").orElseThrow();
        assertThat(URI.create(consentLocation).getPath()).isEqualTo("/oauth2/consent");

        HttpResponse<String> granted = postForm(BASE + "/oauth2/authorize",
                Map.of("client_id", clientId, "state", queryParameter(consentLocation, "state"), "scope", SCOPE));
        assertThat(granted.statusCode()).isEqualTo(302);
        String codeLocation = granted.headers().firstValue("Location").orElseThrow();
        assertThat(codeLocation).startsWith(REDIRECT_URI);
        assertThat(queryParameter(codeLocation, "state")).isEqualTo("scenario-state");

        HttpResponse<String> token = postForm(BASE + "/oauth2/token", Map.of(
                "grant_type", "authorization_code",
                "code", queryParameter(codeLocation, "code"),
                "redirect_uri", REDIRECT_URI,
                "client_id", clientId,
                "code_verifier", pkce.verifier()));
        assertThat(token.statusCode()).isEqualTo(200);
        return MAPPER.readTree(token.body());
    }

    HttpResponse<String> refresh(String clientId, String refreshToken) throws Exception {
        return postForm(BASE + "/oauth2/token",
                Map.of("grant_type", "refresh_token", "client_id", clientId, "refresh_token", refreshToken));
    }

    static String authorizeUrl(String clientId, String challenge, String resource) {
        String url = BASE + "/oauth2/authorize?response_type=code&client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(REDIRECT_URI) + "&scope=" + encode(SCOPE) + "&state=scenario-state"
                + "&code_challenge=" + challenge + "&code_challenge_method=S256";
        return resource == null ? url : url + "&resource=" + encode(resource);
    }

    HttpResponse<String> get(String url, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).GET();
        if (headers.length > 0) {
            request.header(headers[0], headers[1]);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> postJson(String url, String json) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> postForm(String url, Map<String, String> form) throws Exception {
        String body = new LinkedHashMap<>(form).entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        return http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    static String queryParameter(String location, String name) {
        return Arrays.stream(URI.create(location).getRawQuery().split("&"))
                .map(pair -> pair.split("=", 2))
                .filter(pair -> pair[0].equals(name))
                .map(pair -> URLDecoder.decode(pair.length > 1 ? pair[1] : "", StandardCharsets.UTF_8))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No parameter " + name + " in " + location));
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static Pkce pkce() throws NoSuchAlgorithmException {
        byte[] random = new byte[48];
        RANDOM.nextBytes(random);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
    }

    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("No free port for the embedded server", e);
        }
    }

    /** A PKCE verifier and the S256 challenge made from it. */
    record Pkce(String verifier, String challenge) {
    }
}
