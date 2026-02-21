package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * MCP Server stdio 传输自动配置
 *
 * <p>当满足以下条件时激活：
 * <ul>
 *   <li>{@link StdioServerTransportProvider} 类在 classpath 中</li>
 *   <li>{@code lightr.ai.mcp.server.transport} 配置为 {@code STDIO}</li>
 *   <li>{@code lightr.ai.mcp.server.enabled} 为 {@code true}（默认）</li>
 * </ul>
 *
 * <p>激活时会通过 {@link cn.lightr.ai.mcp.server.env.McpStdioEnvironmentPostProcessor}
 * 自动注入以下配置，无需手动添加：
 * <ul>
 *   <li>{@code spring.main.web-application-type=none}</li>
 *   <li>{@code spring.main.banner-mode=off}</li>
 *   <li>{@code logging.pattern.console=}（禁止控制台日志污染 stdout）</li>
 * </ul>
 *
 * @author Lightr
 * @see McpServerProperties
 * @see StdioServerTransportProvider
 * @see cn.lightr.ai.mcp.server.env.McpStdioEnvironmentPostProcessor
 */
@AutoConfiguration(before = McpServerCoreAutoConfiguration.class)
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnClass(StdioServerTransportProvider.class)
@ConditionalOnMissingBean(McpServerTransportProvider.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "transport", havingValue = "STDIO")
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true", matchIfMissing = true)
public class McpServerStdioAutoConfiguration {

    /**
     * 创建 stdio 传输提供者
     *
     * <p>{@link StdioServerTransportProvider} 实现了 {@link McpServerTransportProvider}，
     * 通过进程的 stdin/stdout 与 MCP 客户端通信，无需 HTTP 端点。
     */
    @Bean
    @ConditionalOnMissingBean
    public StdioServerTransportProvider stdioServerTransportProvider(
            @Qualifier("mcpServerObjectMapper") ObjectMapper objectMapper) {

        return new StdioServerTransportProvider(new JacksonMcpJsonMapper(objectMapper));
    }
}
