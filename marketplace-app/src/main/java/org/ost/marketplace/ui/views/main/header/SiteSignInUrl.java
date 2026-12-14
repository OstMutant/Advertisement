package org.ost.marketplace.ui.views.main.header;

import com.vaadin.flow.component.UI;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.ost.marketplace.config.auth.SiteClientRegistrationConfig;
import org.ost.platform.core.AuthServerParameters;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Builds the sign-in entry address the header and the sign-up dialog send the person to, carrying the page language and the current page as the return path. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SiteSignInUrl {

    public static String of(@NonNull Locale locale, @NonNull String currentPath) {
        return SiteClientRegistrationConfig.LOGIN_ENTRY
                + "?" + AuthServerParameters.UI_LOCALES + "=" + URLEncoder.encode(locale.toLanguageTag(), StandardCharsets.UTF_8)
                + "&continue=" + URLEncoder.encode(currentPath, StandardCharsets.UTF_8);
    }

    /** Sends the browser of the given UI to the sign-in entry, returning to the route the UI shows now. */
    public static void open(@NonNull UI ui, @NonNull Locale locale) {
        String route = "/" + ui.getInternals().getActiveViewLocation().getPathWithQueryParameters();
        ui.getPage().setLocation(of(locale, route));
    }
}
