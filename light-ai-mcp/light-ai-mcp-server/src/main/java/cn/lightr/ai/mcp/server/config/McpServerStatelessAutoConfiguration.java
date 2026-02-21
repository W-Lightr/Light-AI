package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.WebMvcStatelessServerTransport;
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
 * MCP Server Stateless HTTP传输自动配置
 * 参考 Spring AI 官方 McpServerStatelessWebMvcAutoConfiguration
 *
 * <p>当满足以下条件时激活：
 * <ul>
 * <li>McpSchema 类在 classpath 中</li>
 * <li>lightr.ai.mcp.server.transport 配置为 STATELESS</li>
 * <li>lightr.ai.mcp.server.enabled 为 true（默认）</li>
 * </ul>
 *
 * @author Lightr
 * @see McpServerProperties
 * @see WebMvcStatelessServerTransport
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@ConditionalOnClass(McpSchema.class)
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "transport", havingValue = "STATELESS")
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true")
public class McpServerStatelessAutoConfiguration {

    /**
     * 创建 Stateless 传输
     */
    @Bean
    @ConditionalOnMissingBean
    public WebMvcStatelessServerTransport webMvcStatelessServerTransport(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper,
            McpServerProperties properties) {

        McpServerProperties.StatelessProperties statelessProps = properties.getStateless();

        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .messageEndpoint(statelessProps.getMcpEndpoint())
                .build();
    }

    /**
     * 创建 Stateless 路由函数
     */
    @Bean
    @ConditionalOnMissingBean(name = "webMvcStatelessServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcStatelessServerRouterFunction(
            WebMvcStatelessServerTransport webMvcStatelessTransport) {
        return webMvcStatelessTransport.getRouterFunction();
    }
}
