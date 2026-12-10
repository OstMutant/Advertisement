package org.ost.counter.config;

import org.ost.platform.core.RateLimitSwitch;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Switches a configuration on only when {@code marketplace.rate-limit.shared} is true; without it the limits count in the memory of each instance. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(name = RateLimitSwitch.SHARED_PROPERTY, havingValue = "true")
public @interface ConditionalOnRateLimitShared {
}
