package cn.lightr.ai.mcp.server.manager;

import cn.lightr.ai.mcp.server.config.McpServerProperties;
import cn.lightr.ai.mcp.server.transport.McpTransportProviderFactory;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.support.ToolCallbacks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MCP服务管理器 - 支持动态加载和删除MCP服务
 *
 * @author Lightr
 */
public class McpServerManager {

    private static final Logger log = LoggerFactory.getLogger(McpServerManager.class);

    private final Map<String, McpSyncServer> servers = new ConcurrentHashMap<>();
    private final Map<String, McpServerTransportProvider> transportProviders = new ConcurrentHashMap<>();

    /**
     * 注册MCP服务
     */
    public void registerServer(String serverId, McpServerProperties.McpServerConfig config, Object... toolBeans) {
        if (servers.containsKey(serverId)) {
            log.warn("MCP服务 {} 已存在，将被替换", serverId);
            removeServer(serverId);
        }

        try {
            // 创建传输层提供者
            McpServerTransportProvider transportProvider = McpTransportProviderFactory.createTransportProvider(
                    config.getTransportType() != null ? config.getTransportType() : McpServerProperties.TransportType.SSE,
                    convertToProperties(config)
            );

            // 构建服务器能力
            McpSchema.ServerCapabilities.Builder capabilitiesBuilder = McpSchema.ServerCapabilities.builder();
            if (config.getCapabilities() != null) {
                if (config.getCapabilities().isTools()) {
                    capabilitiesBuilder.tools(true);
                }
                if (config.getCapabilities().isResources()) {
                    capabilitiesBuilder.resources(true, true);
                }
                if (config.getCapabilities().isPrompts()) {
                    capabilitiesBuilder.prompts(true);
                }
                if (config.getCapabilities().isLogging()) {
                    capabilitiesBuilder.logging();
                }
            }

            // 创建MCP服务器
            McpSyncServer server = McpServer.sync(transportProvider)
                    .serverInfo(config.getName(), config.getVersion())
                    .capabilities(capabilitiesBuilder.build())
                    .tools(McpToolUtils.toSyncToolSpecifications(ToolCallbacks.from(toolBeans)))
                    .build();

            servers.put(serverId, server);
            transportProviders.put(serverId, transportProvider);

            log.info("MCP服务 {} 注册成功: {}-{}", serverId, config.getName(), config.getVersion());
        } catch (Exception e) {
            log.error("注册MCP服务 {} 失败", serverId, e);
            throw new RuntimeException("Failed to register MCP server: " + serverId, e);
        }
    }

    /**
     * 移除MCP服务
     */
    public void removeServer(String serverId) {
        McpSyncServer server = servers.remove(serverId);
        if (server != null) {
            try {
                server.close();
                transportProviders.remove(serverId);
                log.info("MCP服务 {} 已移除", serverId);
            } catch (Exception e) {
                log.error("移除MCP服务 {} 失败", serverId, e);
            }
        }
    }

    /**
     * 获取MCP服务
     */
    public McpSyncServer getServer(String serverId) {
        return servers.get(serverId);
    }

    /**
     * 获取所有服务ID
     */
    public Map<String, McpSyncServer> getAllServers() {
        return new ConcurrentHashMap<>(servers);
    }

    /**
     * 检查服务是否存在
     */
    public boolean hasServer(String serverId) {
        return servers.containsKey(serverId);
    }

    /**
     * 关闭所有服务
     */
    public void shutdown() {
        servers.keySet().forEach(this::removeServer);
    }

    /**
     * 转换配置对象
     */
    private McpServerProperties convertToProperties(McpServerProperties.McpServerConfig config) {
        McpServerProperties properties = new McpServerProperties();
        if (config.getSse() != null) {
            properties.setSse(config.getSse());
        }
        if (config.getHttp() != null) {
            properties.setHttp(config.getHttp());
        }
        return properties;
    }
}
