package org.ost.marketplace.ui.views.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jsoup.Jsoup;

/** Converts HTML to plain text with Jsoup, either as one collapsed line or with its line breaks kept; null or blank input yields an empty string. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HtmlExcerptUtil {

    public static String plainText(String html) {
        if (html == null || html.isBlank()) return "";
        return Jsoup.parse(html).text();
    }

    /** The text as typed into a plain text area: entities decoded and line breaks (newlines and {@code <br>}) kept. */
    public static String editableText(String html) {
        if (html == null || html.isBlank()) return "";
        return Jsoup.parse(html).body().wholeText();
    }
}
