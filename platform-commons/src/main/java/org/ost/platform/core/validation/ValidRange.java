package org.ost.platform.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/** Class-level constraint checking that the named start field is not after the named end field; repeatable. */
@Documented
@Constraint(validatedBy = ValidRangeValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ValidRange.List.class)
public @interface ValidRange {
    String message() default "Invalid range: start must be less than or equal to end";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    String start();

    String end();

    /** Container annotation holding repeated @ValidRange constraints on one type, as @Repeatable requires. */
    @Documented
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface List {
        ValidRange[] value();
    }
}
