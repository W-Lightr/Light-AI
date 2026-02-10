package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP Server 核心自动配置
 * 负责创建 MCP Server 实例和扫描工具
 * 支持单服务器和多服务器模式
 * 支持同步和异步模式
 *
 * @author Lightr
 */
@AutoConfiguration
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true", matchIfMissing = true)
public class McpServerCoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(McpServerCoreAutoConfiguration.class);

    /**
     * 创建 ObjectMapper Bean
     * 用于 JSON 序列化/反序列化
     */
    @Bean(name = "mcpServerObjectMapper")
    @ConditionalOnMissingBean(name = "mcpServerObjectMapper")
    public ObjectMapper mcpServerObjectMapper() {
        return new ObjectMapper();
    }

    /**
     * 创建 MCP Server 实例
     * 依赖于传输提供者（由具体的传输配置类提供）
     */
    @Bean
    @ConditionalOnBean(McpServerTransportProvider.class)
    @ConditionalOnMissingBean
    public McpSyncServer mcpSyncServer(
            McpServerTransportProvider transportProvider,
            McpServerProperties properties,
            ApplicationContext applicationContext) {

        log.info("创建 MCP Server: {}, 版本: {}, 传输类型: {}",
                properties.getName(),
                properties.getVersion(),
                properties.getTransport());

        // 扫描所有工具 Bean
        List<Object> toolBeans = scanToolBeans(applicationContext);

        if (toolBeans.isEmpty()) {
            log.warn("未找到任何工具 Bean（@Tool 或 @McpTool）");
        } else {
            log.info("发现 {} 个工具 Bean", toolBeans.size());
        }

        // 配置服务器能力
        McpServerProperties.Capabilities caps = properties.getCapabilities();
        McpSchema.ServerCapabilities.Builder capabilitiesBuilder = McpSchema.ServerCapabilities.builder();

        if (caps.isTools()) {
            capabilitiesBuilder.tools(true);
        }
        if (caps.isResources()) {
            capabilitiesBuilder.resources(true,true);
        }
        if (caps.isPrompts()) {
            capabilitiesBuilder.prompts(true);
        }
        if (caps.isLogging()) {
            capabilitiesBuilder.logging();
        }

        // 创建 MCP Server
        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo(properties.getName(), properties.getVersion())
                .capabilities(capabilitiesBuilder.build())
                .tools(McpToolUtils.toSyncToolSpecifications(ToolCallbacks.from(toolBeans.toArray())))
                .build();

        log.info("MCP Server 创建成功");
        return server;
    }

    /**
     * 扫描所有包含 @Tool 或 @McpTool 注解方法的 Bean
     */
    private List<Object> scanToolBeans(ApplicationContext applicationContext) {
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
                    }
                    // 支持 Spring AI MCP 的 @McpTool 注解
                    if (method.isAnnotationPresent(McpTool.class)) {
                        hasToolMethods = true;
                        log.debug("发现 @McpTool 方法: {}.{}", beanClass.getSimpleName(), method.getName());
                    }
                }

                if (hasToolMethods) {
                    toolBeans.add(bean);
                    log.debug("注册工具 Bean: {}", beanClass.getSimpleName());
                }
            } catch (Exception e) {
                // 忽略无法实例化的 Bean
                log.trace("跳过 Bean: {}", beanName, e);
            }
        }

        return toolBeans;
    }
}
