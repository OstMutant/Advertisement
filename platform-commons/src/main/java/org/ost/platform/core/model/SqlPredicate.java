package org.ost.platform.core.model;

import lombok.NonNull;

import java.lang.reflect.Array;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** A row restriction built by the module that owns the data, for another module to append to its own statement: the text and the named parameters it binds, never a value inside the text; every parameter name starts with an underscore, a prefix the consuming statement's own parameters never use, so the two cannot collide. */
public record SqlPredicate(@NonNull String sql, @NonNull Map<String, Object> params) {

    private static final Pattern PARAMETER_NAME = Pattern.compile("^_[a-z][A-Za-z0-9]*$");
    private static final Pattern STRING_LITERAL = Pattern.compile("'[^']*+(?:''[^']*+)*+'");
    private static final Pattern PLACEHOLDER = Pattern.compile("(?<!:):([A-Za-z_][A-Za-z0-9_]*)");
    private static final List<String> FORBIDDEN_TOKENS = List.of(";", "--", "/*");

    public SqlPredicate {
        if (sql.isBlank()) {
            throw new IllegalArgumentException("SqlPredicate text must not be blank");
        }
        FORBIDDEN_TOKENS.stream().filter(sql::contains).findFirst().ifPresent(token -> {
            throw new IllegalArgumentException("SqlPredicate text contains " + token + ": " + sql);
        });
        params.keySet().forEach(name -> requireNamedInText(sql, name));
        requireEveryPlaceholderBound(sql, params);
        params = copyOfValues(params);
    }

    /** A copy of the parameters in which every array is a copy too, so the caller cannot change what the predicate binds. */
    @Override
    public Map<String, Object> params() {
        return copyOfValues(params);
    }

    /** The text in parentheses, so an {@code OR} inside cannot loosen the conditions of the statement it joins. */
    public String asCondition() {
        return "(" + sql + ")";
    }

    /** The text as an additional condition: {@code " AND (" + sql + ")"}. */
    public String asAndClause() {
        return " AND " + asCondition();
    }

    private static void requireNamedInText(String sql, String name) {
        if (!PARAMETER_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("SqlPredicate parameter name must start with an underscore and a lower-case letter: " + name);
        }
        if (!Pattern.compile(":" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(sql).find()) {
            throw new IllegalArgumentException("SqlPredicate parameter " + name + " does not occur in the text: " + sql);
        }
    }

    private static void requireEveryPlaceholderBound(String sql, Map<String, Object> params) {
        Matcher placeholder = PLACEHOLDER.matcher(STRING_LITERAL.matcher(sql).replaceAll("''"));
        while (placeholder.find()) {
            if (!params.containsKey(placeholder.group(1))) {
                throw new IllegalArgumentException("SqlPredicate text uses :" + placeholder.group(1) + " without a parameter: " + sql);
            }
        }
    }

    private static Map<String, Object> copyOfValues(Map<String, Object> source) {
        return source.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> copyOfValue(entry.getValue())));
    }

    private static Object copyOfValue(Object value) {
        if (!value.getClass().isArray()) {
            return value;
        }
        int length = Array.getLength(value);
        Object copy = Array.newInstance(value.getClass().getComponentType(), length);
        System.arraycopy(value, 0, copy, 0, length);
        return copy;
    }
}
