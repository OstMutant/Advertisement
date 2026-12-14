package org.ost.marketplace.ui.query.filter;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;

/** Wraps the Bean Validation Validator and exposes property-scoped checks. */
@Service
@RequiredArgsConstructor
public class ValidationService<T> {

    private final Validator validator;

    public boolean isValid(@NonNull T obj) {
        return validator.validate(obj).isEmpty();
    }

    /** Checks field-level constraints on one property; class-level @ValidRange violations are not included. */
    public boolean isValidProperty(@NonNull T obj, @NonNull String property) {
        return validator.validateProperty(obj, property).isEmpty();
    }

    /** Checks all violations, including class-level ones, and reports whether none has the given property as its path. */
    public boolean isValidForProperty(@NonNull T obj, @NonNull String property) {
        Set<ConstraintViolation<T>> violations = validator.validate(obj);
        return violations.stream()
                .noneMatch(v -> property.equals(v.getPropertyPath().toString()));
    }
}