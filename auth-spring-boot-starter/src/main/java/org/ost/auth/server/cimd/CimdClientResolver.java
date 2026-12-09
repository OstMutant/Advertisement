package org.ost.auth.server.cimd;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Fetches the metadata document a URL client id points to and turns it into a public client under the sign-in server's client policy. */
@RequiredArgsConstructor
public class CimdClientResolver {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Set<String> UNSAFE_SCHEMES = Set.of("javascript", "data", "vbscript");

    private final CimdDocumentFetcher fetcher;
    private final ClientSettingsPolicy policy;
    private final boolean allowHttp;

    /** Returns the client the document describes; a fetch problem is a {@link CimdFetchException}, a rule broken by the id or the document an {@link InvalidCimdDocumentException}. */
    public RegisteredClient resolve(@NonNull String clientId) {
        URI address = CimdClientIdUrl.parse(clientId, allowHttp);
        CimdDocument document = read(fetcher.fetch(address));
        if (!clientId.equals(document.clientId())) {
            throw new InvalidCimdDocumentException("The client_id of the document is not its address");
        }
        requirePublicClient(document);
        requireSafeRedirectUris(document.redirectUris());
        return build(clientId, document);
    }

    private static CimdDocument read(byte[] body) {
        try {
            return Optional.ofNullable(MAPPER.readValue(body, CimdDocument.class))
                    .orElseThrow(() -> new InvalidCimdDocumentException("The client metadata document is empty"));
        } catch (JacksonException e) {
            throw new InvalidCimdDocumentException("The client metadata document is not valid JSON", e);
        }
    }

    private static void requirePublicClient(CimdDocument document) {
        if (StringUtils.hasText(document.tokenEndpointAuthMethod())
                && !ClientAuthenticationMethod.NONE.getValue().equals(document.tokenEndpointAuthMethod())) {
            throw new InvalidCimdDocumentException("Only token_endpoint_auth_method none is accepted");
        }
    }

    private static void requireSafeRedirectUris(List<String> redirectUris) {
        if (redirectUris == null || redirectUris.isEmpty()) {
            throw new InvalidCimdDocumentException("redirect_uris must not be empty");
        }
        redirectUris.forEach(CimdClientResolver::requireSafeRedirectUri);
    }

    private static void requireSafeRedirectUri(String redirectUri) {
        if (redirectUri == null) {
            throw new InvalidCimdDocumentException("A redirect URI is not valid");
        }
        try {
            URI parsed = new URI(redirectUri);
            if (parsed.getScheme() == null || parsed.getFragment() != null || UNSAFE_SCHEMES.contains(parsed.getScheme().toLowerCase())) {
                throw new InvalidCimdDocumentException("A redirect URI is not allowed");
            }
        } catch (URISyntaxException e) {
            throw new InvalidCimdDocumentException("A redirect URI is not valid", e);
        }
    }

    private RegisteredClient build(String clientId, CimdDocument document) {
        try {
            RegisteredClient.Builder builder = RegisteredClient.withId(clientId)
                    .clientId(clientId)
                    .clientName(Optional.ofNullable(document.clientName()).filter(StringUtils::hasText).orElse(clientId))
                    .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                    .redirectUris(uris -> uris.addAll(document.redirectUris()))
                    .authorizationGrantTypes(types -> grantTypes(document).forEach(types::add))
                    .scopes(scopes -> scopes.addAll(scopes(document)));
            return policy.apply(builder.build());
        } catch (IllegalArgumentException | OAuth2AuthenticationException e) {
            throw new InvalidCimdDocumentException("The client metadata document asks for something this server does not grant", e);
        }
    }

    private static List<AuthorizationGrantType> grantTypes(CimdDocument document) {
        List<String> declared = Optional.ofNullable(document.grantTypes()).filter(types -> !types.isEmpty())
                .orElse(List.of(AuthorizationGrantType.AUTHORIZATION_CODE.getValue()));
        return declared.stream().map(AuthorizationGrantType::new).toList();
    }

    private static Set<String> scopes(CimdDocument document) {
        return StringUtils.hasText(document.scope()) ? Set.of(StringUtils.tokenizeToStringArray(document.scope(), " ")) : Set.of();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CimdDocument(@JsonProperty("client_id") String clientId,
                                @JsonProperty("client_name") String clientName,
                                @JsonProperty("redirect_uris") List<String> redirectUris,
                                @JsonProperty("token_endpoint_auth_method") String tokenEndpointAuthMethod,
                                @JsonProperty("grant_types") List<String> grantTypes,
                                @JsonProperty("scope") String scope) {
    }
}
