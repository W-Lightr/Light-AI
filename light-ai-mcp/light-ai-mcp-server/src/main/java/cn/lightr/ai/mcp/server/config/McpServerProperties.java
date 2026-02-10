package cn.lightr.ai.mcp.server.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * MCP服务器配置属性
 * 参考Spring AI官方配置结构
 *
 * @author Lightr
 */
@AutoConfiguration
@ConfigurationProperties(prefix = "lightr.ai.mcp.server")
public class McpServerProperties {

    /**
     * 是否启用MCP服务
     */
    private boolean enabled = true;

    /**
     * 服务器模式: SYNC（同步）, ASYNC（异步）
     */
    private ServerMode mode = ServerMode.SYNC;

    /**
     * 传输类型: SSE, STATELESS, STREAMABLE, STDIO
     */
    private TransportType transport = TransportType.SSE;

    /**
     * 服务器名称
     */
    private String name = "MCP Server";

    /**
     * 服务器版本
     */
    private String version = "1.0.0";

    /**
     * SSE传输配置
     */
    private SseProperties sse = new SseProperties();

    /**
     * Streamable HTTP传输配置
     */
    private StreamableHttpProperties streamableHttp = new StreamableHttpProperties();

    /**
     * Stateless HTTP传输配置
     */
    private StatelessProperties stateless = new StatelessProperties();

    /**
     * 服务器能力配置
     */
    private Capabilities capabilities = new Capabilities();

    /**
     * 多服务器配置
     * key: 服务器ID
     * value: 服务器配置
     */
    private Map<String, ServerConfig> servers = new HashMap<>();

    // Getters and Setters
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public ServerMode getMode() {
        return mode;
    }

    public void setMode(ServerMode mode) {
        this.mode = mode;
    }

    public TransportType getTransport() {
        return transport;
    }

    public void setTransport(TransportType transport) {
        this.transport = transport;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public SseProperties getSse() {
        return sse;
    }

    public void setSse(SseProperties sse) {
        this.sse = sse;
    }

    public StreamableHttpProperties getStreamableHttp() {
        return streamableHttp;
    }

    public void setStreamableHttp(StreamableHttpProperties streamableHttp) {
        this.streamableHttp = streamableHttp;
    }

    public StatelessProperties getStateless() {
        return stateless;
    }

    public void setStateless(StatelessProperties stateless) {
        this.stateless = stateless;
    }

    public Capabilities getCapabilities() {
        return capabilities;
    }

    public void setCapabilities(Capabilities capabilities) {
        this.capabilities = capabilities;
    }

    public Map<String, ServerConfig> getServers() {
        return servers;
    }

    public void setServers(Map<String, ServerConfig> servers) {
        this.servers = servers;
    }

    /**
     * 服务器模式枚举
     */
    public enum ServerMode {
        /**
         * 同步模式 - 使用 McpSyncServer
         */
        SYNC,

        /**
         * 异步模式 - 使用 McpAsyncServer
         */
        ASYNC
    }

    /**
     * 传输类型枚举
     */
    public enum TransportType {
        /**
         * Server-Sent Events (SSE) 传输
         */
        SSE,

        /**
         * Stateless HTTP 传输
         */
        STATELESS,

        /**
         * Streamable HTTP 传输
         */
        STREAMABLE,

        /**
         * Standard I/O 传输
         */
        STDIO
    }

    /**
     * 单个服务器配置
     */
    public static class ServerConfig {
        /**
         * 是否启用此服务器
         */
        private boolean enabled = true;

        /**
         * 服务器模式
         */
        private ServerMode mode = ServerMode.SYNC;

        /**
         * 传输类型
         */
        private TransportType transport = TransportType.SSE;

        /**
         * 服务器名称
         */
        private String name;

        /**
         * 服务器版本
         */
        private String version = "1.0.0";

        /**
         * SSE传输配置
         */
        private SseProperties sse;

        /**
         * Streamable HTTP传输配置
         */
        private StreamableHttpProperties streamableHttp;

        /**
         * Stateless HTTP传输配置
         */
        private StatelessProperties stateless;

        /**
         * 服务器能力配置
         */
        private Capabilities capabilities;

        /**
         * 工具类列表（完全限定类名）
         */
        private String[] toolClasses;

        // Getters and Setters
        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public ServerMode getMode() {
            return mode;
        }

        public void setMode(ServerMode mode) {
            this.mode = mode;
        }

        public TransportType getTransport() {
            return transport;
        }

        public void setTransport(TransportType transport) {
            this.transport = transport;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public SseProperties getSse() {
            return sse;
        }

        public void setSse(SseProperties sse) {
            this.sse = sse;
        }

        public StreamableHttpProperties getStreamableHttp() {
            return streamableHttp;
        }

        public void setStreamableHttp(StreamableHttpProperties streamableHttp) {
            this.streamableHttp = streamableHttp;
        }

        public StatelessProperties getStateless() {
            return stateless;
        }

        public void setStateless(StatelessProperties stateless) {
            this.stateless = stateless;
        }

        public Capabilities getCapabilities() {
            return capabilities;
        }

        public void setCapabilities(Capabilities capabilities) {
            this.capabilities = capabilities;
        }

        public String[] getToolClasses() {
            return toolClasses;
        }

        public void setToolClasses(String[] toolClasses) {
            this.toolClasses = toolClasses;
        }
    }

    /**
     * SSE传输配置
     * 对应 McpServerSseWebMvcAutoConfiguration
     */
    public static class SseProperties {
        /**
         * 基础URL
         */
        private String baseUrl = "";

        /**
         * SSE端点路径
         */
        private String sseEndpoint = "/mcp/sse";

        /**
         * 消息端点路径
         */
        private String sseMessageEndpoint = "/mcp/message";

        /**
         * 保持连接间隔
         */
        private Duration keepAliveInterval = Duration.ofSeconds(30);

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getSseEndpoint() {
            return sseEndpoint;
        }

        public void setSseEndpoint(String sseEndpoint) {
            this.sseEndpoint = sseEndpoint;
        }

        public String getSseMessageEndpoint() {
            return sseMessageEndpoint;
        }

        public void setSseMessageEndpoint(String sseMessageEndpoint) {
            this.sseMessageEndpoint = sseMessageEndpoint;
        }

        public Duration getKeepAliveInterval() {
            return keepAliveInterval;
        }

        public void setKeepAliveInterval(Duration keepAliveInterval) {
            this.keepAliveInterval = keepAliveInterval;
        }
    }

    /**
     * Streamable HTTP传输配置
     * 对应 McpServerStreamableHttpWebMvcAutoConfiguration
     */
    public static class StreamableHttpProperties {
        /**
         * MCP端点路径
         */
        private String mcpEndpoint = "/mcp";

        /**
         * 保持连接间隔
         */
        private Duration keepAliveInterval = Duration.ofSeconds(30);

        /**
         * 是否禁止DELETE操作
         */
        private boolean disallowDelete = false;

        public String getMcpEndpoint() {
            return mcpEndpoint;
        }

        public void setMcpEndpoint(String mcpEndpoint) {
            this.mcpEndpoint = mcpEndpoint;
        }

        public Duration getKeepAliveInterval() {
            return keepAliveInterval;
        }

        public void setKeepAliveInterval(Duration keepAliveInterval) {
            this.keepAliveInterval = keepAliveInterval;
        }

        public boolean isDisallowDelete() {
            return disallowDelete;
        }

        public void setDisallowDelete(boolean disallowDelete) {
            this.disallowDelete = disallowDelete;
        }
    }

    /**
     * Stateless HTTP传输配置
     * 对应 McpServerStatelessWebMvcAutoConfiguration
     */
    public static class StatelessProperties {
        /**
         * MCP端点路径
         */
        private String mcpEndpoint = "/mcp";

        public String getMcpEndpoint() {
            return mcpEndpoint;
        }

        public void setMcpEndpoint(String mcpEndpoint) {
            this.mcpEndpoint = mcpEndpoint;
        }
    }

    /**
     * 服务器能力配置
     */
    public static class Capabilities {
        /**
         * 是否支持工具调用
         */
        private boolean tools = true;

        /**
         * 是否支持资源访问
         */
        private boolean resources = false;

        /**
         * 是否支持提示词
         */
        private boolean prompts = false;

        /**
         * 是否支持日志记录
         */
        private boolean logging = true;

        public boolean isTools() {
            return tools;
        }

        public void setTools(boolean tools) {
            this.tools = tools;
        }

        public boolean isResources() {
            return resources;
        }

        public void setResources(boolean resources) {
            this.resources = resources;
        }

        public boolean isPrompts() {
            return prompts;
        }

        public void setPrompts(boolean prompts) {
            this.prompts = prompts;
        }

        public boolean isLogging() {
            return logging;
        }

        public void setLogging(boolean logging) {
            this.logging = logging;
        }
    }
}
