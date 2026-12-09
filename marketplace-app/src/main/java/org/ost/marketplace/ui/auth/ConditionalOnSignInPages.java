package org.ost.marketplace.ui.auth;

import org.ost.platform.core.AuthServerSwitch;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Switches a class of the sign-in pages on only when the sign-in server is enabled. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(name = AuthServerSwitch.ENABLED_PROPERTY, havingValue = "true")
public @interface ConditionalOnSignInPages {
}
