package org.ost.mcp.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/** Auto-configuration that component-scans org.ost.mcp and binds McpProperties and McpAuthProperties; registered through the AutoConfiguration.imports file. */
@AutoConfiguration
@ComponentScan("org.ost.mcp")
@EnableConfigurationProperties({McpProperties.class, McpAuthProperties.class})
public class McpAutoConfiguration {
}
