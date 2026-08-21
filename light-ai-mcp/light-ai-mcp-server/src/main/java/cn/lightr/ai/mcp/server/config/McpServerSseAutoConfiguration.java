package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import tools.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcSseServerTransportProvider;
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
 * MCP Server SSE 传输自动配置
 *
 * <p>激活条件：{@code lightr.ai.mcp.server.transport=SSE}（默认）且服务器已启用。
 *
 * @author Lightr
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@ConditionalOnClass(WebMvcSseServerTransportProvider.class)
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerSseAutoConfiguration.EnabledSseCondition.class)
public class McpServerSseAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(McpServerTransportProviderBase.class)
    public WebMvcSseServerTransportProvider webMvcSseServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") JsonMapper objectMapper,
            McpServerProperties properties) {

        McpServerProperties.SseProperties sse = properties.getSse();
        return WebMvcSseServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .baseUrl(sse.getBaseUrl())
                .sseEndpoint(sse.getSseEndpoint())
                .messageEndpoint(sse.getSseMessageEndpoint())
                .keepAliveInterval(sse.getKeepAliveInterval())
                .build();
    }

    @Bean
    @ConditionalOnMissingBean(name = "webMvcSseServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcSseServerRouterFunction(
            WebMvcSseServerTransportProvider transportProvider) {
        return transportProvider.getRouterFunction();
    }

    public static class EnabledSseCondition extends AllNestedConditions {
        public EnabledSseCondition() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
        static class EnabledCondition {}

        @ConditionalOnProperty(prefix = McpServerProperties.CONFIG_PREFIX, name = "transport", havingValue = "SSE", matchIfMissing = true)
        static class SseCondition {}
    }
}

