package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.manager.McpServerManager;
import io.modelcontextprotocol.server.transport.WebMvcSseServerTransportProvider;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.function.RouterFunction;

import java.util.Map;

/**
 * MCP服务器自动配置
 *
 * @author Lightr
 */
@AutoConfiguration
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MCPAutoConfigure {

    private static final Logger log = LoggerFactory.getLogger(MCPAutoConfigure.class);

    @Autowired
    private McpServerProperties properties;

    @Autowired
    private ApplicationContext applicationContext;

    /**
     * 注册MCP服务管理器
     */
    @Bean
    @ConditionalOnMissingBean
    public McpServerManager mcpServerManager() {
        McpServerManager manager = new McpServerManager();

        // 初始化配置的服务器
        Map<String, McpServerProperties.McpServerConfig> servers = properties.getServers();
        if (servers != null && !servers.isEmpty()) {
            servers.forEach((serverId, config) -> {
                if (config.isEnabled()) {
                    try {
                        // 合并默认配置
                        mergeDefaultConfig(config);

                        // 注册服务器（不传入工具Beans，由用户手动注册）
                        manager.registerServer(serverId, config);
                        log.info("已注册MCP服务器: {}", serverId);
                    } catch (Exception e) {
                        log.error("注册MCP服务器 {} 失败", serverId, e);
                    }
                }
            });
        }

        return manager;
    }

    /**
     * 注册SSE传输提供者（用于SSE类型）
     */
    @Bean
    @ConditionalOnProperty(prefix = "lightr.ai.mcp", name = "transport-type", havingValue = "SSE", matchIfMissing = true)
    @ConditionalOnMissingBean
    public WebMvcSseServerTransportProvider sseServerTransportProvider() {
        return WebMvcSseServerTransportProvider.builder()
                .messageEndpoint(properties.getSse().getMessageEndpoint())
                .build();
    }

    /**
     * 注册SSE路由函数
     */
    @Bean
    @ConditionalOnProperty(prefix = "lightr.ai.mcp", name = "transport-type", havingValue = "SSE", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "mcpRouterFunction")
    public RouterFunction<?> mcpRouterFunction(WebMvcSseServerTransportProvider transportProvider) {
        return transportProvider.getRouterFunction();
    }

    /**
     * 合并默认配置
     */
    private void mergeDefaultConfig(McpServerProperties.McpServerConfig config) {
        if (config.getTransportType() == null) {
            config.setTransportType(properties.getTransportType());
        }
        if (config.getSse() == null) {
            config.setSse(properties.getSse());
        }
        if (config.getHttp() == null) {
            config.setHttp(properties.getHttp());
        }
        if (config.getCapabilities() == null) {
            config.setCapabilities(properties.getCapabilities());
        }
    }

    /**
     * 应用关闭时清理资源
     */
    @PreDestroy
    public void destroy() {
        McpServerManager manager = applicationContext.getBean(McpServerManager.class);
        if (manager != null) {
            manager.shutdown();
            log.info("MCP服务器已关闭");
        }
    }
}
