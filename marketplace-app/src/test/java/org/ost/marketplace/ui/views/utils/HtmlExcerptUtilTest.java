package org.ost.marketplace.ui.views.utils;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The editable text keeps what the author typed, the excerpt text is one collapsed line. */
class HtmlExcerptUtilTest {

    @Test
    void editableText_keepsNewlinesAndDecodesEntities() {
        assertThat(HtmlExcerptUtil.editableText("It&#39;s good\nsecond line &amp; more")).isEqualTo("It's good\nsecond line & more");
    }

    @Test
    void editableText_turnsBreakTagsIntoNewlines() {
        assertThat(HtmlExcerptUtil.editableText("one<br>two")).isEqualTo("one\ntwo");
    }

    @Test
    void editableText_nullAndBlankGiveAnEmptyString() {
        assertThat(HtmlExcerptUtil.editableText(null)).isEmpty();
        assertThat(HtmlExcerptUtil.editableText("  ")).isEmpty();
    }

    @Test
    void plainText_collapsesLineBreaksIntoOneLine() {
        assertThat(HtmlExcerptUtil.plainText("one\ntwo")).isEqualTo("one two");
    }
}
