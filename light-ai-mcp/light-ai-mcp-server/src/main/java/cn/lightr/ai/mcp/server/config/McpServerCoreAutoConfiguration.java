package cn.lightr.ai.mcp.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.provider.tool.AsyncMcpToolProvider;
import org.springaicommunity.mcp.provider.tool.SyncMcpToolProvider;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * MCP Server 核心自动配置
 * 负责创建 MCP Server 实例和扫描工具
 *
 * <p>支持两种工具注解：
 * <ul>
 *   <li>{@code @Tool}（Spring AI）→ 通过 {@link ToolCallbacks#from} 转换</li>
 *   <li>{@code @McpTool}（Spring AI Community）→ 通过 {@link SyncMcpToolProvider} /
 *       {@link AsyncMcpToolProvider} 转换</li>
 * </ul>
 *
 * <p>根据 {@code lightr.ai.mcp.server.mode} 配置决定创建同步或异步服务器：
 * <ul>
 *   <li>{@code mode: SYNC}（默认）→ 创建 {@link McpSyncServer}</li>
 *   <li>{@code mode: ASYNC} → 创建 {@link McpAsyncServer}</li>
 * </ul>
 *
 * @author Lightr
 */
@AutoConfiguration
@EnableConfigurationProperties(McpServerProperties.class)
@ConditionalOnProperty(prefix = "lightr.ai.mcp.server", name = "enabled", havingValue = "true", matchIfMissing = true)
public class McpServerCoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(McpServerCoreAutoConfiguration.class);

    /**
     * 创建 ObjectMapper Bean，用于 JSON 序列化/反序列化
     */
    @Bean(name = "mcpServerObjectMapper")
    @ConditionalOnMissingBean(name = "mcpServerObjectMapper")
    public ObjectMapper mcpServerObjectMapper() {
        return new ObjectMapper();
    }

    /**
     * 同步模式：创建 {@link McpSyncServer}
     *
     * <p>条件：
     * <ul>
     *   <li>存在 {@link McpServerTransportProvider} Bean</li>
     *   <li>{@code mode} 为 {@code SYNC} 或未配置（默认）</li>
     *   <li>不存在已有的 {@link McpSyncServer} Bean</li>
     * </ul>
     */
    @Bean
    @ConditionalOnBean(McpServerTransportProvider.class)
    @ConditionalOnMissingBean(McpSyncServer.class)
    @ConditionalOnProperty(
            prefix = "lightr.ai.mcp.server",
            name = "mode",
            havingValue = "SYNC",
            matchIfMissing = true
    )
    public McpSyncServer mcpSyncServer(
            McpServerTransportProvider transportProvider,
            McpServerProperties properties,
            ApplicationContext applicationContext) {

        log.info("创建同步 MCP Server: {}, 版本: {}, 传输类型: {}",
                properties.getName(), properties.getVersion(), properties.getTransport());

        ToolScanResult scanResult = scanToolBeans(applicationContext);
        logScanResult(scanResult);

        // 合并两类工具的 SyncToolSpecification
        List<McpServerFeatures.SyncToolSpecification> allSpecs = new ArrayList<>();

        // @Tool Bean → ToolCallbacks.from() → toSyncToolSpecifications()
        if (!scanResult.toolBeans.isEmpty()) {
            allSpecs.addAll(McpToolUtils.toSyncToolSpecifications(
                    ToolCallbacks.from(scanResult.toolBeans.toArray())));
        }

        // @McpTool Bean → SyncMcpToolProvider
        if (!scanResult.mcpToolBeans.isEmpty()) {
            allSpecs.addAll(new SyncMcpToolProvider(scanResult.mcpToolBeans).getToolSpecifications());
        }

        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo(properties.getName(), properties.getVersion())
                .capabilities(buildCapabilities(properties))
                .tools(allSpecs)
                .build();

        log.info("同步 MCP Server 创建成功，注册工具数: {}", allSpecs.size());
        return server;
    }

    /**
     * 异步模式：创建 {@link McpAsyncServer}
     *
     * <p>条件：
     * <ul>
     *   <li>存在 {@link McpServerTransportProvider} Bean</li>
     *   <li>{@code mode} 显式配置为 {@code ASYNC}</li>
     *   <li>不存在已有的 {@link McpAsyncServer} Bean</li>
     * </ul>
     */
    @Bean
    @ConditionalOnBean(McpServerTransportProvider.class)
    @ConditionalOnMissingBean(McpAsyncServer.class)
    @ConditionalOnProperty(
            prefix = "lightr.ai.mcp.server",
            name = "mode",
            havingValue = "ASYNC"
    )
    public McpAsyncServer mcpAsyncServer(
            McpServerTransportProvider transportProvider,
            McpServerProperties properties,
            ApplicationContext applicationContext) {

        log.info("创建异步 MCP Server: {}, 版本: {}, 传输类型: {}",
                properties.getName(), properties.getVersion(), properties.getTransport());

        ToolScanResult scanResult = scanToolBeans(applicationContext);
        logScanResult(scanResult);

        // 合并两类工具的 AsyncToolSpecification
        List<McpServerFeatures.AsyncToolSpecification> allSpecs = new ArrayList<>();

        // @Tool Bean → ToolCallbacks.from() → toAsyncToolSpecifications()
        if (!scanResult.toolBeans.isEmpty()) {
            allSpecs.addAll(McpToolUtils.toAsyncToolSpecifications(
                    ToolCallbacks.from(scanResult.toolBeans.toArray())));
        }

        // @McpTool Bean → AsyncMcpToolProvider
        if (!scanResult.mcpToolBeans.isEmpty()) {
            allSpecs.addAll(new AsyncMcpToolProvider(scanResult.mcpToolBeans).getToolSpecifications());
        }

        McpAsyncServer server = McpServer.async(transportProvider)
                .serverInfo(properties.getName(), properties.getVersion())
                .capabilities(buildCapabilities(properties))
                .tools(allSpecs)
                .build();

        log.info("异步 MCP Server 创建成功，注册工具数: {}", allSpecs.size());
        return server;
    }

    private McpSchema.ServerCapabilities buildCapabilities(McpServerProperties properties) {
        McpServerProperties.Capabilities caps = properties.getCapabilities();
        McpSchema.ServerCapabilities.Builder builder = McpSchema.ServerCapabilities.builder();

        if (caps.isTools())     builder.tools(true);
        if (caps.isResources()) builder.resources(true, true);
        if (caps.isPrompts())   builder.prompts(true);
        if (caps.isLogging())   builder.logging();

        return builder.build();
    }

    /**
     * 扫描工具 Bean，按注解类型分组。
     * <ul>
     *   <li>{@code toolBeans} — 含有 {@code @Tool} 方法的 Bean</li>
     *   <li>{@code mcpToolBeans} — 仅含 {@code @McpTool} 方法的 Bean</li>
     * </ul>
     * 两组互斥：同一 Bean 同时有 @Tool 和 @McpTool 时，归入 toolBeans（优先走 Spring AI 路径）。
     */
    private ToolScanResult scanToolBeans(ApplicationContext applicationContext) {
        List<Object> toolBeans = new ArrayList<>();
        List<Object> mcpToolBeans = new ArrayList<>();

        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            try {
                Object bean = applicationContext.getBean(beanName);
                if (bean == null) continue;

                Class<?> beanClass = bean.getClass();
                boolean hasToolAnnotation = false;
                boolean hasMcpToolAnnotation = false;

                for (Method method : beanClass.getDeclaredMethods()) {
                    if (method.isAnnotationPresent(Tool.class)) {
                        hasToolAnnotation = true;
                        log.debug("发现 @Tool 方法: {}.{}", beanClass.getSimpleName(), method.getName());
                    }
                    if (method.isAnnotationPresent(McpTool.class)) {
                        hasMcpToolAnnotation = true;
                        log.debug("发现 @McpTool 方法: {}.{}", beanClass.getSimpleName(), method.getName());
                    }
                }

                if (hasToolAnnotation) {
                    toolBeans.add(bean);
                    log.debug("注册 @Tool Bean: {}", beanClass.getSimpleName());
                } else if (hasMcpToolAnnotation) {
                    mcpToolBeans.add(bean);
                    log.debug("注册 @McpTool Bean: {}", beanClass.getSimpleName());
                }
            } catch (Exception e) {
                log.trace("跳过 Bean: {}", beanName, e);
            }
        }

        return new ToolScanResult(toolBeans, mcpToolBeans);
    }

    private void logScanResult(ToolScanResult result) {
        int total = result.toolBeans.size() + result.mcpToolBeans.size();
        if (total == 0) {
            log.warn("未找到任何工具 Bean（@Tool 或 @McpTool）");
        } else {
            log.info("发现工具 Bean: @Tool={}, @McpTool={}", result.toolBeans.size(), result.mcpToolBeans.size());
        }
    }

    private static class ToolScanResult {
        final List<Object> toolBeans;
        final List<Object> mcpToolBeans;

        ToolScanResult(List<Object> toolBeans, List<Object> mcpToolBeans) {
            this.toolBeans = toolBeans;
            this.mcpToolBeans = mcpToolBeans;
        }
    }
}
