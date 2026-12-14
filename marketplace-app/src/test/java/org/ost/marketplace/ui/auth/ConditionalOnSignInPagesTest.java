package org.ost.marketplace.ui.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks that a class annotated with {@link ConditionalOnSignInPages} is registered only when the sign-in server is enabled. */
class ConditionalOnSignInPagesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SignInPagesProbe.class);

    @Test
    void enabledSwitch_registersTheClass() {
        runner.withPropertyValues("marketplace.auth.server.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(SignInPagesProbe.class));
    }

    @Test
    void disabledSwitch_doesNotRegisterTheClass() {
        runner.withPropertyValues("marketplace.auth.server.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SignInPagesProbe.class));
    }

    @Test
    void missingSwitch_doesNotRegisterTheClass() {
        runner.run(context -> assertThat(context).doesNotHaveBean(SignInPagesProbe.class));
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnSignInPages
    static class SignInPagesProbe {
    }
}
