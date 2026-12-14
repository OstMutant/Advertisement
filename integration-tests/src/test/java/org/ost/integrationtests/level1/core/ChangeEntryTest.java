package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Named;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.ChangeEntry.FieldChange;
import org.ost.platform.core.model.ChangeEntry.ListChange;
import org.ost.platform.core.model.ChangeEntry.ListChange.Item;
import org.ost.platform.core.model.ChangeEntry.MediaChange;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link ChangeEntry} reports which field an entry touches and renames or replaces only the matching field's values. */
class ChangeEntryTest {

    static Stream<Arguments> touchesFieldCases() {
        return Stream.of(
                Arguments.of(Named.of("FieldChange of the field", new FieldChange("a", "x", "y")), "a", true),
                Arguments.of(Named.of("FieldChange of another field", new FieldChange("a", "x", "y")), "b", false),
                Arguments.of(Named.of("ListChange of the field", new ListChange("a", List.of(), List.of())), "a", true),
                Arguments.of(Named.of("ListChange of another field", new ListChange("a", List.of(), List.of())), "b", false),
                Arguments.of(Named.of("MediaChange", new MediaChange("x", "y")), "a", false)
        );
    }

    @ParameterizedTest(name = "{0} touches \"{1}\": {2}")
    @MethodSource("touchesFieldCases")
    void touchesField_matchesOnlyAnEntryWithThatField(ChangeEntry entry, String name, boolean expected) {
        assertThat(entry.touchesField(name)).isEqualTo(expected);
    }

    static Stream<Arguments> mapFieldCases() {
        return Stream.of(
                Arguments.of(Named.of("FieldChange", new FieldChange("a", "x", "y")),
                        Named.of("renamed FieldChange", new FieldChange("a!", "x", "y"))),
                Arguments.of(Named.of("ListChange", new ListChange("a", List.of(new Item("p", false)), List.of(new Item("q", true)))),
                        Named.of("renamed ListChange", new ListChange("a!", List.of(new Item("p", false)), List.of(new Item("q", true)))))
        );
    }

    @ParameterizedTest(name = "{0} is renamed with the field name")
    @MethodSource("mapFieldCases")
    void mapField_renamesTheFieldAndKeepsTheValues(ChangeEntry entry, ChangeEntry expected) {
        assertThat(entry.mapField(f -> f + "!")).isEqualTo(expected);
    }

    @Test
    void mapField_mediaChange_isReturnedUnchanged() {
        MediaChange media = new MediaChange("x", "y");

        assertThat(media.mapField(f -> f + "!")).isSameAs(media);
    }

    static Stream<Arguments> replaceIfFieldCases() {
        return Stream.of(
                Arguments.of(Named.of("FieldChange of the field", new FieldChange("a", "x", "y")), "a",
                        Named.of("values replaced", new FieldChange("a", "x!", "y!"))),
                Arguments.of(Named.of("FieldChange of another field", new FieldChange("a", "x", "y")), "b",
                        Named.of("unchanged", new FieldChange("a", "x", "y"))),
                Arguments.of(Named.of("ListChange of the field", new ListChange("a", List.of(), List.of())), "a",
                        Named.of("unchanged", new ListChange("a", List.of(), List.of()))),
                Arguments.of(Named.of("MediaChange", new MediaChange("x", "y")), "a",
                        Named.of("unchanged", new MediaChange("x", "y")))
        );
    }

    @ParameterizedTest(name = "{0} for \"{1}\"")
    @MethodSource("replaceIfFieldCases")
    void replaceIfField_onlyTouchesAFieldChangeOfThatField(ChangeEntry entry, String name, ChangeEntry expected) {
        assertThat(entry.replaceIfField(name, from -> from + "!", to -> to + "!")).isEqualTo(expected);
    }

    static Stream<Arguments> plainCases() {
        return Stream.of(
                Arguments.of(Named.of("item added", new ListChange("categoryIds", List.of(),
                        List.of(new Item("A", false), new Item("B", false)))), new FieldChange("categoryIds", "", "A, B")),
                Arguments.of(Named.of("item removed", new ListChange("categoryIds",
                        List.of(new Item("A", false), new Item("B", false)), List.of())), new FieldChange("categoryIds", "A, B", "")),
                Arguments.of(Named.of("list changed", new ListChange("categoryIds",
                        List.of(new Item("A", false)), List.of(new Item("B", false)))), new FieldChange("categoryIds", "A", "B")),
                Arguments.of(Named.of("already deleted taxon", new ListChange("categoryIds",
                        List.of(new Item("A", true)), List.of(new Item("A", true)))), new FieldChange("categoryIds", "A", "A")),
                Arguments.of(Named.of("both sides empty", new ListChange("categoryIds", List.of(), List.of())),
                        new FieldChange("categoryIds", "", "")),
                Arguments.of(Named.of("field change", new FieldChange("title", "x", "y")), new FieldChange("title", "x", "y")),
                Arguments.of(Named.of("media change", new MediaChange("x", "y")), new MediaChange("x", "y")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("plainCases")
    void plain_joinsTheListValuesAndLeavesOtherEntriesUnchanged(ChangeEntry entry, ChangeEntry expected) {
        assertThat(entry.plain()).isEqualTo(expected);
    }

    static Stream<Arguments> previousCases() {
        return Stream.of(
                Arguments.of(Named.of("field change with a previous value", new FieldChange("title", "x", "y")), true),
                Arguments.of(Named.of("field change with a null previous value", new FieldChange("title", null, "y")), false),
                Arguments.of(Named.of("field change with a blank previous value", new FieldChange("title", " ", "y")), false),
                Arguments.of(Named.of("media change with a previous value", new MediaChange("x", "y")), true),
                Arguments.of(Named.of("media change with a null previous value", new MediaChange(null, "y")), false),
                Arguments.of(Named.of("media change with a blank previous value", new MediaChange("", "y")), false),
                Arguments.of(Named.of("list change with previous items", new ListChange("categoryIds", List.of(new Item("A", false)), List.of())), true),
                Arguments.of(Named.of("list change without previous items", new ListChange("categoryIds", List.of(), List.of(new Item("A", false)))), false));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("previousCases")
    void hasPrevious_isTrueOnlyWhenThereIsAPreviousValue(ChangeEntry entry, boolean expected) {
        assertThat(entry.hasPrevious()).isEqualTo(expected);
    }
}
