package org.ost.sanitizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Covers HtmlSanitizer: tag stripping, formatting, links, blocks and pre kept, the visible-text cap with tags excluded, blank-input passthrough, and the refusal of a required text with no visible characters. */
class HtmlSanitizerTest {

    @Test
    void sanitize_disallowedTag_isStripped() {
        assertThat(HtmlSanitizer.sanitize("<script>alert(1)</script><p>hi</p>", 100))
                .isEqualTo("<p>hi</p>");
    }

    @Test
    void sanitize_formattingLinksBlocksAndPre_arePreserved() {
        String html = "<p><strong>bold</strong> <a href=\"https://example.com\">link</a></p><pre>code</pre>";
        // Sanitizers.LINKS adds rel="nofollow" to every <a href>, the standard OWASP behavior.
        String expected = "<p><strong>bold</strong> <a href=\"https://example.com\" rel=\"nofollow\">link</a></p><pre>code</pre>";
        assertThat(HtmlSanitizer.sanitize(html, 100)).isEqualTo(expected);
    }

    @Test
    void sanitize_visibleTextAtMaxLength_isAllowed() {
        String html = "<p>" + "a".repeat(10) + "</p>";
        assertThat(HtmlSanitizer.sanitize(html, 10)).isEqualTo(html);
    }

    @Test
    void sanitize_visibleTextOverMaxLength_throws() {
        String html = "<p>" + "a".repeat(11) + "</p>";
        assertThatThrownBy(() -> HtmlSanitizer.sanitize(html, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum length");
    }

    @Test
    void sanitize_tagsDoNotCountTowardVisibleLength() {
        String html = "<p><strong><em>" + "a".repeat(10) + "</em></strong></p>";
        assertThat(HtmlSanitizer.sanitize(html, 10)).isEqualTo(html);
    }

    @Test
    void sanitize_blankInput_isReturnedUnchanged() {
        assertThat(HtmlSanitizer.sanitize("   ", 10)).isEqualTo("   ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "<p></p>", "<p><br></p>", "   ", "<p> </p><p>&nbsp;</p>"})
    void sanitizeRequired_textWithNoVisibleCharacters_throws(String html) {
        assertThatThrownBy(() -> HtmlSanitizer.sanitizeRequired(html, 100))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("visible characters");
    }

    @ParameterizedTest
    @ValueSource(strings = {"hello", "<p>hello</p>", "<script>x</script><p>hello</p>", "<p><strong>hi</strong></p>"})
    void sanitizeRequired_textWithVisibleCharacters_isKeptSanitized(String html) {
        assertThat(HtmlSanitizer.sanitizeRequired(html, 100)).doesNotContain("<script>").containsAnyOf("hello", "hi");
    }

    @Test
    void sanitizeRequired_visibleTextOverMaxLength_stillThrowsTheLengthError() {
        assertThatThrownBy(() -> HtmlSanitizer.sanitizeRequired("<p>" + "a".repeat(11) + "</p>", 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum length");
    }
}
