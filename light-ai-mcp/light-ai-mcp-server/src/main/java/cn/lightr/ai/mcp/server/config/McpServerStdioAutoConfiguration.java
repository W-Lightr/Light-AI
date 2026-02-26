package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpServerTransportProviderBase;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

/**
 * MCP Server STDIO 传输自动配置
 *
 * <p>激活条件：{@code lightr.ai.mcp.server.transport=STDIO} 且服务器已启用。
 *
 * <p>激活时会通过 {@link cn.lightr.ai.mcp.server.env.McpStdioEnvironmentPostProcessor}
 * 自动注入以下配置：
 * <ul>
 *   <li>{@code spring.main.web-application-type=none}</li>
 *   <li>{@code spring.main.banner-mode=off}</li>
 *   <li>{@code logging.pattern.console=}（禁止控制台日志污染 stdout）</li>
 *   <li>{@code logging.file.name=stdiolog.log}</li>
 * </ul>
 *
 * @author Lightr
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@ConditionalOnClass(StdioServerTransportProvider.class)
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerStdioAutoConfiguration.EnabledStdioCondition.class)
public class McpServerStdioAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(McpServerTransportProviderBase.class)
    public StdioServerTransportProvider stdioServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper) {
        return new StdioServerTransportProvider(new JacksonMcpJsonMapper(objectMapper));
    }

    public static class EnabledStdioCondition extends AllNestedConditions {
        public EnabledStdioCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
        static class EnabledCondition {}

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "STDIO")
        static class StdioCondition {}
    }
}

