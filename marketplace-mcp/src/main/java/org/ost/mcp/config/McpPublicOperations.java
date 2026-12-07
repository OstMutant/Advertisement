package org.ost.mcp.config;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.mcp.tools.PublicOperation;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** The names of the tools an anonymous caller may run, collected once at start from the singleton beans' methods that carry both {@code @McpTool} and {@link PublicOperation}: the only source of the public set. */
@Component
@RequiredArgsConstructor
public class McpPublicOperations implements SmartInitializingSingleton {

    private final ListableBeanFactory beans;

    private volatile Set<String> names;

    /** Collects the public tool names from every singleton bean, looking through AOP proxies to the target class. */
    @Override
    public void afterSingletonsInstantiated() {
        names = Arrays.stream(beans.getBeanNamesForType(Object.class, false, false))
                .map(beans::getBean)
                .map(AopUtils::getTargetClass)
                .flatMap(type -> MethodIntrospector.<McpTool>selectMethods(type, McpPublicOperations::publicTool).values().stream())
                .map(McpTool::name)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Whether the tool of this name is a public operation; fails before the set is collected. */
    public boolean isPublic(@NonNull String toolName) {
        return names().contains(toolName);
    }

    /** The collected public tool names; fails before the set is collected. */
    public Set<String> names() {
        Set<String> collected = names;
        if (collected == null) {
            throw new IllegalStateException("The public tool names are collected after the singletons are instantiated");
        }
        return collected;
    }

    private static McpTool publicTool(Method method) {
        return AnnotatedElementUtils.hasAnnotation(method, PublicOperation.class)
                ? AnnotatedElementUtils.findMergedAnnotation(method, McpTool.class)
                : null;
    }
}
