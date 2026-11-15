package org.ost.marketplace.ui.query.filter;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.ost.marketplace.ui.query.filter.ValidationService;

import java.util.function.BiPredicate;

/** Factory of BiPredicates for ValidationService-based filter validation. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ValidationPredicates {

    /** Range predicate using isValidForProperty, so class-level @ValidRange violations mapped to a property also fail it. */
    public static <F> BiPredicate<ValidationService<F>, F> range(String start, String end) {
        return (v, dto) -> v.isValidForProperty(dto, start) && v.isValidForProperty(dto, end);
    }
}