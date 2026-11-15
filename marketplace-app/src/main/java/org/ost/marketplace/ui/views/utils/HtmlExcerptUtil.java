package org.ost.marketplace.ui.views.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jsoup.Jsoup;

/** Converts HTML to plain text with Jsoup; null or blank input yields an empty string. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HtmlExcerptUtil {

    public static String plainText(String html) {
        if (html == null || html.isBlank()) return "";
        return Jsoup.parse(html).text();
    }
}
