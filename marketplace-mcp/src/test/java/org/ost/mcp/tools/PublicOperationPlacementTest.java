package org.ost.mcp.tools;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Guards that {@link PublicOperation} sits only on {@code @McpTool} methods of the module's own classes. */
class PublicOperationPlacementTest {

    @Test
    void publicOperationSitsOnlyOnToolMethods() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return true;
            }
        };
        scanner.addIncludeFilter((reader, factory) -> true);

        List<Method> marked = scanner.findCandidateComponents("org.ost.mcp").stream()
                .map(definition -> load(definition.getBeanClassName()))
                .flatMap(type -> Arrays.stream(type.getDeclaredMethods()))
                .filter(method -> AnnotatedElementUtils.hasAnnotation(method, PublicOperation.class))
                .toList();

        assertThat(marked).hasSize(16);
        assertThat(marked).allSatisfy(method -> assertThat(AnnotatedElementUtils.hasAnnotation(method, McpTool.class))
                .as(method.toString()).isTrue());
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
