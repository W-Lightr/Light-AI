package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import tools.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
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
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * MCP Server Streamable HTTP 传输自动配置
 *
 * <p>激活条件：{@code lightr.ai.mcp.server.transport=STREAMABLE} 且服务器已启用。
 *
 * @author Lightr
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@ConditionalOnClass(WebMvcStreamableServerTransportProvider.class)
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerStreamableAutoConfiguration.EnabledStreamableCondition.class)
public class McpServerStreamableAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(McpServerTransportProviderBase.class)
    public WebMvcStreamableServerTransportProvider webMvcStreamableServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") JsonMapper objectMapper,
            McpServerProperties properties) {

        McpServerProperties.StreamableHttpProperties streamable = properties.getStreamableHttp();
        return WebMvcStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .mcpEndpoint(streamable.getMcpEndpoint())
                .keepAliveInterval(streamable.getKeepAliveInterval())
                .disallowDelete(streamable.isDisallowDelete())
                .build();
    }

    @Bean
    @ConditionalOnMissingBean(name = "webMvcStreamableServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcStreamableServerRouterFunction(
            WebMvcStreamableServerTransportProvider provider) {
        return provider.getRouterFunction();
    }

    public static class EnabledStreamableCondition extends AllNestedConditions {
        public EnabledStreamableCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
        static class EnabledCondition {}

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "STREAMABLE")
        static class StreamableCondition {}
    }
}

