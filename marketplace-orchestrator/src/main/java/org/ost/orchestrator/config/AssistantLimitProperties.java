package org.ost.orchestrator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Binds the {@code marketplace.assistant-limits} prefix: how many advertisements one account may create and delete a day through a delegated pass. */
@ConfigurationProperties(prefix = "marketplace.assistant-limits")
public record AssistantLimitProperties(
        @DefaultValue("20") int createdPerDay,
        @DefaultValue("10") int deletedPerDay
) {}
