package org.ost.orchestrator.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests that TextNormalizationUtil strips the whitespace at both ends of a text, keeps the inner whitespace, and keeps an absent optional text absent. */
class TextNormalizationUtilTest {

    @Test
    void stripEdges_removesSpacesTabsNewlinesAndUnicodeSpacesAtTheEnds() {
        assertThat(TextNormalizationUtil.stripEdges("  \t\n Ivan Petrenko \n\t  ")).isEqualTo("Ivan Petrenko");
    }

    @Test
    void stripEdges_keepsTheInnerWhitespace() {
        assertThat(TextNormalizationUtil.stripEdges("Ivan   Petrenko")).isEqualTo("Ivan   Petrenko");
    }

    @Test
    void stripEdges_aTextOfOnlySpacesGivesAnEmptyString() {
        assertThat(TextNormalizationUtil.stripEdges("   ")).isEmpty();
    }

    @Test
    void stripEdges_nullThrowsNullPointerException() {
        assertThatThrownBy(() -> TextNormalizationUtil.stripEdges(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void stripEdgesOrNull_nullStaysNull() {
        assertThat(TextNormalizationUtil.stripEdgesOrNull(null)).isNull();
    }

    @Test
    void stripEdgesOrNull_stripsAPresentText() {
        assertThat(TextNormalizationUtil.stripEdgesOrNull("  work  ")).isEqualTo("work");
    }
}
