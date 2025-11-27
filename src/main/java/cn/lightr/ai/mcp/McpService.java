package cn.lightr.ai.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * @author Lightr
 * @Description MCP 服务 高层 MCP 管理服务
 */
@Slf4j
@Service
public class McpService {

    private final McpClient mcpClient;
    private final Map<String, McpServer> servers = new ConcurrentHashMap<>();
    private final Map<String, List<McpTool>> serverTools = new ConcurrentHashMap<>();

    public McpService(McpClient mcpClient) {
        this.mcpClient = mcpClient;
    }

    /**
     * 注册 MCP 服务器
     */
    public Mono<Void> registerServer(McpServer server) {
        return Mono.fromRunnable(() -> {
            servers.put(server.getId(), server);
            log.debug("注册 MCP 服务器: {}", server.getName());
        });
    }

    /**
     * 启动服务器
     */
    public Mono<Void> startServer(String serverId) {
        McpServer server = servers.get(serverId);
        if (server == null) {
            return Mono.error(new IllegalArgumentException("Server not found: " + serverId));
        }

        return mcpClient.startServer(server)
                .then(refreshServerTools(serverId));
    }

    /**
     * 停止服务器
     */
    public Mono<Void> stopServer(String serverId) {
        return mcpClient.stopServer(serverId)
                .doOnSuccess(v -> serverTools.remove(serverId));
    }

    /**
     * 刷新服务器工具列表
     */
    public Mono<Void> refreshServerTools(String serverId) {
        return mcpClient.listTools(serverId)
                .doOnSuccess(tools -> {
                    serverTools.put(serverId, tools);
                    log.debug("刷新服务器工具: {} - {} 个工具", serverId, tools.size());
                })
                .then();
    }

    /**
     * 获取所有可用工具
     */
    public List<McpTool> getAllTools() {
        return serverTools.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toList());
    }

    /**
     * 调用工具
     */
    public Mono<Object> callTool(String toolName, Map<String, Object> arguments) {
        // 查找工具所属的服务器
        for (Map.Entry<String, List<McpTool>> entry : serverTools.entrySet()) {
            String serverId = entry.getKey();
            List<McpTool> tools = entry.getValue();

            boolean hasTool = tools.stream()
                    .anyMatch(t -> t.getName().equals(toolName));

            if (hasTool) {
                return mcpClient.callTool(serverId, toolName, arguments);
            }
        }

        return Mono.error(new IllegalArgumentException("Tool not found: " + toolName));
    }

    /**
     * 启动所有自动启动的服务器
     */
    public Mono<Void> startAutoStartServers() {
        List<Mono<Void>> starts = servers.values().stream()
                .filter(server -> Boolean.TRUE.equals(server.getAutoStart()))
                .map(server -> startServer(server.getId()))
                .collect(Collectors.toList());

        return Flux.concat(starts).then();
    }
}
