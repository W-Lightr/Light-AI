package cn.lightr.ai.mcp.server.config;

import cn.lightr.ai.mcp.server.manager.McpServerManager;
import io.modelcontextprotocol.server.transport.WebMvcSseServerTransportProvider;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.function.RouterFunction;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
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

        // 扫描所有带有 @Tool 注解的 Bean
        List<Object> toolBeans = scanToolBeans();

        // 初始化配置的服务器
        Map<String, McpServerProperties.McpServerConfig> servers = properties.getServers();
        if (servers != null && !servers.isEmpty()) {
            servers.forEach((serverId, config) -> {
                if (config.isEnabled()) {
                    try {
                        // 合并默认配置
                        mergeDefaultConfig(config);

                        // 如果是 STDIO 类型，需要传入工具 Beans
                        if (config.getTransportType() == McpServerProperties.TransportType.STDIO) {
                            if (!toolBeans.isEmpty()) {
                                manager.registerServer(serverId, config, toolBeans.toArray());
                                log.info("已注册 STDIO MCP服务器: {} (包含 {} 个工具Bean)", serverId, toolBeans.size());
                            } else {
                                log.warn("STDIO MCP服务器 {} 未找到任何工具Bean", serverId);
                                manager.registerServer(serverId, config);
                            }
                        } else {
                            // SSE/HTTP 类型可以不传工具，由用户手动注册
                            manager.registerServer(serverId, config);
                            log.info("已注册MCP服务器: {}", serverId);
                        }
                    } catch (Exception e) {
                        log.error("注册MCP服务器 {} 失败", serverId, e);
                    }
                }
            });
        }

        return manager;
    }

    /**
     * 扫描所有包含 @Tool 或 @McpTool 注解方法的 Bean
     */
    private List<Object> scanToolBeans() {
        List<Object> toolBeans = new ArrayList<>();
        String[] beanNames = applicationContext.getBeanDefinitionNames();

        for (String beanName : beanNames) {
            try {
                Object bean = applicationContext.getBean(beanName);
                if (bean == null) continue;

                // 检查这个 Bean 的类是否有任何方法标注了 @Tool 或 @McpTool
                Class<?> beanClass = bean.getClass();
                boolean hasToolMethods = false;

                for (Method method : beanClass.getDeclaredMethods()) {
                    // 支持 Spring AI 的 @Tool 注解
                    if (method.isAnnotationPresent(Tool.class)) {
                        hasToolMethods = true;
                        log.debug("发现 @Tool 方法: {}.{}", beanClass.getSimpleName(), method.getName());
                        break;
                    }
                    // 支持 Spring AI MCP 的 @McpTool 注解
                    if (method.isAnnotationPresent(McpTool.class)) {
                        hasToolMethods = true;
                        log.debug("发现 @McpTool 方法: {}.{}", beanClass.getSimpleName(), method.getName());
                        break;
                    }
                }

                if (hasToolMethods) {
                    toolBeans.add(bean);
                    log.debug("注册工具Bean: {}", beanClass.getSimpleName());
                }
            } catch (Exception e) {
                // 忽略无法实例化的 Bean
                log.trace("跳过Bean: {}", beanName, e);
            }
        }

        log.debug("扫描到 {} 个包含工具方法的Bean（支持 @Tool 和 @McpTool）", toolBeans.size());
        return toolBeans;
    }

    /**
     * 为 STDIO 类型自动创建 ToolCallbackProvider（如果配置了 STDIO 服务器）
     */
    @Bean
    @ConditionalOnProperty(prefix = "lightr.ai.mcp", name = "transport-type", havingValue = "STDIO")
    @ConditionalOnMissingBean(name = "mcpToolCallbackProvider")
    public ToolCallbackProvider mcpToolCallbackProvider() {
        List<Object> toolBeans = scanToolBeans();

        if (toolBeans.isEmpty()) {
            log.debug("未找到任何带有 @Tool 或 @McpTool 注解的Bean，ToolCallbackProvider 将为空");
            return MethodToolCallbackProvider.builder().build();
        }

        log.debug("为 STDIO 传输创建 ToolCallbackProvider，包含 {} 个工具Bean", toolBeans.size());
        return MethodToolCallbackProvider.builder()
                .toolObjects(toolBeans.toArray())
                .build();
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
