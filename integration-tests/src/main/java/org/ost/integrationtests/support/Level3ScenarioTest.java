package org.ost.integrationtests.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;

/** Every Level 3 test class boots {@link RestApiTestStack} with the same properties, so Spring caches one shared context/connection pool instead of one per test class (a distinct set per class exhausted real Postgres connections). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(classes = RestApiTestStack.class, properties = "marketplace.registration.max-per-hour=100000")
@RestApiTestAutoConfig
public @interface Level3ScenarioTest {
}
