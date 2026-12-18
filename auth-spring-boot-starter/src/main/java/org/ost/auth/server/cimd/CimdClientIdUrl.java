package org.ost.auth.server.cimd;

import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;

/** The rules a client id must meet to be read as a client metadata document address. */
@UtilityClass
public class CimdClientIdUrl {

    public static final int MAX_LENGTH = 2048;

    /** True when the id has the shape of a web address, which is what sends it to the document lookup. */
    public static boolean looksLikeUrl(@NonNull String clientId) {
        return clientId.startsWith("https://") || clientId.startsWith("http://");
    }

    /** True when the id is longer than any client id may be, so it is turned away before it is used as a key or fetched. */
    public static boolean isTooLong(@NonNull String clientId) {
        return clientId.length() > MAX_LENGTH;
    }

    /** Returns the address to fetch, or throws when the id is too long or is not an https address (http only when {@code allowHttp}) with a host, a real path, no user info and no fragment. */
    public static URI parse(@NonNull String clientId, boolean allowHttp) {
        if (isTooLong(clientId)) {
            throw new InvalidCimdDocumentException("The client id is too long");
        }
        URI uri = toUri(clientId);
        boolean schemeAllowed = "https".equals(uri.getScheme()) || (allowHttp && "http".equals(uri.getScheme()));
        if (!schemeAllowed || !StringUtils.hasText(uri.getHost()) || uri.getUserInfo() != null || uri.getFragment() != null
                || !hasRealPath(uri)) {
            throw new InvalidCimdDocumentException("The client id is not an allowed client metadata document address");
        }
        return uri;
    }

    private static URI toUri(String clientId) {
        try {
            return new URI(clientId);
        } catch (URISyntaxException e) {
            throw new InvalidCimdDocumentException("The client id is not a valid address", e);
        }
    }

    private static boolean hasRealPath(URI uri) {
        String path = uri.getPath();
        return StringUtils.hasText(path) && !"/".equals(path)
                && Arrays.stream(path.split("/")).noneMatch(segment -> ".".equals(segment) || "..".equals(segment));
    }
}
