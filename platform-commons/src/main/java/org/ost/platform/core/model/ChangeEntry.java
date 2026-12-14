package org.ost.platform.core.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** One audit change: a field from/to pair, a list-valued field from/to pair or a media before/after pair, serialized with a type discriminator. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ChangeEntry.FieldChange.class, name = "field"),
        @JsonSubTypes.Type(value = ChangeEntry.MediaChange.class, name = "media"),
        @JsonSubTypes.Type(value = ChangeEntry.ListChange.class, name = "list")
})
public sealed interface ChangeEntry
        permits ChangeEntry.FieldChange, ChangeEntry.MediaChange, ChangeEntry.ListChange {

    /** Field-level variant whose from and to are pre-rendered strings, not typed values. */
    record FieldChange(String field, String from, String to) implements ChangeEntry {

        @Override
        public Optional<String> fieldName() {
            return Optional.of(field);
        }

        @Override
        public boolean hasPrevious() {
            return from != null && !from.isBlank();
        }

        @Override
        public ChangeEntry mapField(UnaryOperator<String> fieldFn) {
            return new FieldChange(fieldFn.apply(field), from, to);
        }

        @Override
        public ChangeEntry replaceIfField(String fieldName, UnaryOperator<String> fromFn, UnaryOperator<String> toFn) {
            return fieldName.equals(field) ? new FieldChange(field, fromFn.apply(from), toFn.apply(to)) : this;
        }
    }

    /** Media-level variant with string before and after values, built where a media change is detected. */
    record MediaChange(String before, String after) implements ChangeEntry {

        @Override
        public Optional<String> fieldName() {
            return Optional.empty();
        }

        @Override
        public boolean hasPrevious() {
            return before != null && !before.isBlank();
        }
    }

    /** List-valued variant of a field, whose items say whether the element they name was deleted. */
    record ListChange(String field, List<Item> from, List<Item> to) implements ChangeEntry {

        /** One list element: its plain text and whether the entity it names is deleted. */
        public record Item(String text, boolean deleted) {}

        @Override
        public Optional<String> fieldName() {
            return Optional.of(field);
        }

        @Override
        public boolean hasPrevious() {
            return !from.isEmpty();
        }

        @Override
        public ChangeEntry mapField(UnaryOperator<String> fieldFn) {
            return new ListChange(fieldFn.apply(field), from, to);
        }

        @Override
        public ChangeEntry plain() {
            return new FieldChange(field, joined(from), joined(to));
        }

        private static String joined(List<Item> items) {
            return items.stream().map(Item::text).collect(Collectors.joining(", "));
        }
    }

    /** The name of the field this entry changes; empty for a media change, which has none. */
    Optional<String> fieldName();

    /** True when the value before the change was set. */
    boolean hasPrevious();

    /** True when this entry changes the field {@code name}. */
    default boolean touchesField(String name) {
        return fieldName().filter(name::equals).isPresent();
    }

    /** Returns this entry unchanged; a field change of {@code fieldName} overrides this to apply {@code fromFn}/{@code toFn}. */
    default ChangeEntry replaceIfField(String fieldName, UnaryOperator<String> fromFn, UnaryOperator<String> toFn) {
        return this;
    }

    /** Returns this entry unchanged; an entry with a field name overrides this to map that name via {@code fieldFn}. */
    default ChangeEntry mapField(UnaryOperator<String> fieldFn) {
        return this;
    }

    /** Returns this entry unchanged; a list-valued entry overrides this to join its items into one comma-separated text. */
    default ChangeEntry plain() {
        return this;
    }
}
