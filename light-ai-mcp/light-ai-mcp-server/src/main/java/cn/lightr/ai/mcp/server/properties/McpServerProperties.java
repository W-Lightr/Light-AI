package cn.lightr.ai.mcp.server.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * MCP 服务器配置属性
 *
 * @author Lightr
 */
@ConfigurationProperties(prefix = McpServerProperties.CONFIG_PREFIX)
public class McpServerProperties {

    public static final String CONFIG_PREFIX = "lightr.ai.mcp.server";

    /**
     * 是否启用 MCP 服务
     */
    private boolean enabled = true;

    /**
     * 服务器 API 类型：SYNC（同步）或 ASYNC（异步）
     */
    private ApiType type = ApiType.SYNC;

    /**
     * 传输协议：SSE、STREAMABLE、STATELESS、STDIO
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
     * 服务器说明，提供给客户端的交互指引
     */
    private String instructions = null;

    /**
     * 请求超时时长
     */
    private Duration requestTimeout = Duration.ofSeconds(20);

    /**
     * SSE 传输配置
     */
    private SseProperties sse = new SseProperties();

    /**
     * Streamable HTTP 传输配置
     */
    private StreamableHttpProperties streamableHttp = new StreamableHttpProperties();

    /**
     * Stateless HTTP 传输配置
     */
    private StatelessProperties stateless = new StatelessProperties();

    /**
     * 服务器能力配置
     */
    private Capabilities capabilities = new Capabilities();

    /**
     * @Tool 注解扫描配置
     */
    private ToolAnnotationScannerProperties toolAnnotationScanner = new ToolAnnotationScannerProperties();

    /**
     * 按工具名指定响应 MIME 类型（可选）
     * key: 工具名，value: MIME 类型字符串
     */
    private Map<String, String> toolResponseMimeType = new HashMap<>();

    // ---- Getters & Setters ----

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public ApiType getType() {
        return type;
    }

    public void setType(ApiType type) {
        Assert.notNull(type, "type must not be null");
        this.type = type;
    }

    public TransportType getTransport() {
        return transport;
    }

    public void setTransport(TransportType transport) {
        Assert.notNull(transport, "transport must not be null");
        this.transport = transport;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        Assert.hasText(name, "name must not be empty");
        this.name = name;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        Assert.hasText(version, "version must not be empty");
        this.version = version;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public Duration getRequestTimeout() {
        return requestTimeout;
    }

    public void setRequestTimeout(Duration requestTimeout) {
        Assert.notNull(requestTimeout, "requestTimeout must not be null");
        this.requestTimeout = requestTimeout;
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

    public ToolAnnotationScannerProperties getToolAnnotationScanner() {
        return toolAnnotationScanner;
    }

    public void setToolAnnotationScanner(ToolAnnotationScannerProperties toolAnnotationScanner) {
        this.toolAnnotationScanner = toolAnnotationScanner;
    }

    public Map<String, String> getToolResponseMimeType() {
        return toolResponseMimeType;
    }

    public void setToolResponseMimeType(Map<String, String> toolResponseMimeType) {
        this.toolResponseMimeType = toolResponseMimeType;
    }

    // ---- Enums ----

    /**
     * 服务器 API 类型
     */
    public enum ApiType {
        /** 同步模式 - 使用 McpSyncServer */
        SYNC,
        /** 异步模式 - 使用 McpAsyncServer */
        ASYNC
    }

    /**
     * 传输协议类型
     */
    public enum TransportType {
        /** Server-Sent Events (HTTP) */
        SSE,
        /** Stateless HTTP */
        STATELESS,
        /** Streamable HTTP */
        STREAMABLE,
        /** Standard I/O */
        STDIO
    }

    // ---- Nested config classes ----

    /**
     * SSE 传输配置
     */
    public static class SseProperties {
        private String baseUrl = "";
        private String sseEndpoint = "/sse";
        private String sseMessageEndpoint = "/message";
        private Duration keepAliveInterval = Duration.ofSeconds(30);

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getSseEndpoint() { return sseEndpoint; }
        public void setSseEndpoint(String sseEndpoint) { this.sseEndpoint = sseEndpoint; }
        public String getSseMessageEndpoint() { return sseMessageEndpoint; }
        public void setSseMessageEndpoint(String sseMessageEndpoint) { this.sseMessageEndpoint = sseMessageEndpoint; }
        public Duration getKeepAliveInterval() { return keepAliveInterval; }
        public void setKeepAliveInterval(Duration keepAliveInterval) { this.keepAliveInterval = keepAliveInterval; }
    }

    /**
     * Streamable HTTP 传输配置
     */
    public static class StreamableHttpProperties {
        private String mcpEndpoint = "/mcp";
        private Duration keepAliveInterval = Duration.ofSeconds(30);
        private boolean disallowDelete = false;

        public String getMcpEndpoint() { return mcpEndpoint; }
        public void setMcpEndpoint(String mcpEndpoint) { this.mcpEndpoint = mcpEndpoint; }
        public Duration getKeepAliveInterval() { return keepAliveInterval; }
        public void setKeepAliveInterval(Duration keepAliveInterval) { this.keepAliveInterval = keepAliveInterval; }
        public boolean isDisallowDelete() { return disallowDelete; }
        public void setDisallowDelete(boolean disallowDelete) { this.disallowDelete = disallowDelete; }
    }

    /**
     * Stateless HTTP 传输配置
     */
    public static class StatelessProperties {
        private String mcpEndpoint = "/mcp";

        public String getMcpEndpoint() { return mcpEndpoint; }
        public void setMcpEndpoint(String mcpEndpoint) { this.mcpEndpoint = mcpEndpoint; }
    }

    /**
     * 服务器能力配置
     */
    public static class Capabilities {
        private boolean tool = true;
        private boolean resource = false;
        private boolean prompt = false;
        private boolean completion = false;
        private boolean logging = true;

        public boolean isTool() { return tool; }
        public void setTool(boolean tool) { this.tool = tool; }
        public boolean isResource() { return resource; }
        public void setResource(boolean resource) { this.resource = resource; }
        public boolean isPrompt() { return prompt; }
        public void setPrompt(boolean prompt) { this.prompt = prompt; }
        public boolean isCompletion() { return completion; }
        public void setCompletion(boolean completion) { this.completion = completion; }
        public boolean isLogging() { return logging; }
        public void setLogging(boolean logging) { this.logging = logging; }
    }

    /**
     * @Tool 注解扫描配置
     */
    public static class ToolAnnotationScannerProperties {
        /**
         * 是否启用 @Tool 注解自动扫描
         */
        private boolean enabled = true;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }
}
