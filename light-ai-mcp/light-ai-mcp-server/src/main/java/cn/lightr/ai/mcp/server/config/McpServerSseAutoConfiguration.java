package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.WebMvcSseServerTransportProvider;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * MCP Server SSE传输自动配置
 * 参考 Spring AI 官方 McpServerSseWebMvcAutoConfiguration
 *
 * <p>当满足以下条件时激活：
 * <ul>
 * <li>WebMvcSseServerTransportProvider 类在 classpath 中</li>
 * <li>lightr.ai.mcp.server.transport 配置为 SSE</li>
 * <li>lightr.ai.mcp.server.enabled 为 true（默认）</li>
 * </ul>
 *
 * @author Lightr
 * @see McpServerProperties
 * @see WebMvcSseServerTransportProvider
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnClass(WebMvcSseServerTransportProvider.class)
@ConditionalOnMissingBean(McpServerTransportProvider.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "transport", havingValue = "SSE", matchIfMissing = true)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true")
public class McpServerSseAutoConfiguration {

    /**
     * 创建 SSE 传输提供者
     */
    @Bean
    @ConditionalOnMissingBean
    public WebMvcSseServerTransportProvider webMvcSseServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper,
            McpServerProperties properties) {

        McpServerProperties.SseProperties sseProps = properties.getSse();

        return WebMvcSseServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .baseUrl(sseProps.getBaseUrl())
                .sseEndpoint(sseProps.getSseEndpoint())
                .messageEndpoint(sseProps.getSseMessageEndpoint())
                .keepAliveInterval(sseProps.getKeepAliveInterval())
                .build();
    }

    /**
     * 创建 SSE 路由函数
     */
    @Bean
    @ConditionalOnMissingBean(name = "webMvcSseServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcSseServerRouterFunction(
            WebMvcSseServerTransportProvider transportProvider) {
        return transportProvider.getRouterFunction();
    }
}
