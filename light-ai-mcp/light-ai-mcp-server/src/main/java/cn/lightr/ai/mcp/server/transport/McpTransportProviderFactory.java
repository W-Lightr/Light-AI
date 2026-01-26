package cn.lightr.ai.mcp.server.transport;

import cn.lightr.ai.mcp.server.config.McpServerProperties;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.server.transport.WebMvcSseServerTransportProvider;

import io.modelcontextprotocol.spec.McpServerTransportProvider;

/**
 * MCP传输层提供者工厂
 *
 * @author Lightr
 */
public class McpTransportProviderFactory {

    /**
     * 根据配置创建传输层提供者
     */
    public static McpServerTransportProvider createTransportProvider(McpServerProperties.TransportType type,
                                                                       McpServerProperties properties) {
        switch (type) {
            case SSE:
                return createSseTransportProvider(properties.getSse());
            case STDIO:
                return createStdioTransportProvider();
            case HTTP:
                return createHttpTransportProvider(properties.getHttp());
            default:
                throw new IllegalArgumentException("Unsupported transport type: " + type);
        }
    }

    /**
     * 创建SSE传输提供者
     */
    private static McpServerTransportProvider createSseTransportProvider(McpServerProperties.SseConfig config) {
        return WebMvcSseServerTransportProvider.builder()
                .messageEndpoint(config.getMessageEndpoint())
                .build();
    }

    /**
     * 创建STDIO传输提供者
     */
    private static McpServerTransportProvider createStdioTransportProvider() {
        return new StdioServerTransportProvider(McpJsonMapper.createDefault());
    }

    /**
     * 创建HTTP传输提供者
     */
    private static McpServerTransportProvider createHttpTransportProvider(McpServerProperties.HttpConfig config) {
        // HTTP传输需要额外实现，这里先返回SSE作为fallback
        return WebMvcSseServerTransportProvider.builder()
                .messageEndpoint(config.getEndpoint())
                .build();
    }
}
