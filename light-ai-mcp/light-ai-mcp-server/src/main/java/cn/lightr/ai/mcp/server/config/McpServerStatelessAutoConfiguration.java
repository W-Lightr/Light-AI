package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.properties.McpServerProperties;
import tools.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * MCP Server Stateless HTTP 传输层自动配置。
 *
 * <p>仅负责创建 {@link WebMvcStatelessServerTransport} 传输对象和对应的路由函数，
 * 服务器实例的创建由 {@link McpServerCoreStatelessAutoConfiguration} 负责。
 *
 * <p>激活条件：{@code lightr.ai.mcp.server.transport=STATELESS} 且服务器已启用。
 *
 * @author Lightr
 */
@AutoConfiguration(before = McpServerCoreStatelessAutoConfiguration.class)
@ConditionalOnClass(McpSchema.class)
@EnableConfigurationProperties(McpServerProperties.class)
@Conditional(McpServerStatelessCondition.class)
public class McpServerStatelessAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(McpStatelessServerTransport.class)
    public WebMvcStatelessServerTransport webMvcStatelessServerTransport(
            @Qualifier("mcpServerObjectMapper") JsonMapper objectMapper,
            McpServerProperties properties) {

        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .messageEndpoint(properties.getStateless().getMcpEndpoint())
                .build();
    }

    @Bean
    @ConditionalOnMissingBean(name = "webMvcStatelessServerRouterFunction")
    public RouterFunction<ServerResponse> webMvcStatelessServerRouterFunction(
            WebMvcStatelessServerTransport transport) {
        return transport.getRouterFunction();
    }
}
