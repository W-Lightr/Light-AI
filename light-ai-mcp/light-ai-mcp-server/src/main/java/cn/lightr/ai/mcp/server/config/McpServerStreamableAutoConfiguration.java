package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.WebMvcStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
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
 * MCP Server Streamable HTTP传输自动配置
 * 参考 Spring AI 官方 McpServerStreamableHttpWebMvcAutoConfiguration
 *
 * <p>当满足以下条件时激活：
 * <ul>
 * <li>McpSchema 类在 classpath 中</li>
 * <li>lightr.ai.mcp.server.transport 配置为 STREAMABLE</li>
 * <li>lightr.ai.mcp.server.enabled 为 true（默认）</li>
 * </ul>
 *
 * @author Lightr
 * @see McpServerProperties
 * @see WebMvcStreamableServerTransportProvider
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@ConditionalOnClass(McpSchema.class)
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "transport", havingValue = "STREAMABLE")
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true")
public class McpServerStreamableAutoConfiguration {

    /**
     * 创建 Streamable 传输提供者
     */
    @Bean
    @ConditionalOnMissingBean
    public WebMvcStreamableServerTransportProvider webMvcStreamableServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper,
            McpServerProperties properties) {

        McpServerProperties.StreamableHttpProperties streamableProps = properties.getStreamableHttp();

        return WebMvcStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .mcpEndpoint(streamableProps.getMcpEndpoint())
                .keepAliveInterval(streamableProps.getKeepAliveInterval())
                .disallowDelete(streamableProps.isDisallowDelete())
                .build();
    }

    /**
     * 创建 Streamable 路由函数
     */
    @Bean
    @ConditionalOnMissingBean(name = "webMvcStreamableServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcStreamableServerRouterFunction(
            WebMvcStreamableServerTransportProvider webMvcProvider) {
        return webMvcProvider.getRouterFunction();
    }
}
