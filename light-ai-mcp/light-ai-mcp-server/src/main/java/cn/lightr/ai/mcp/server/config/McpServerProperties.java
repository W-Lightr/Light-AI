package cn.lightr.ai.mcp.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * MCP服务器配置属性
 *
 * @author Lightr
 */
@ConfigurationProperties(prefix = "lightr.ai.mcp")
public class McpServerProperties {

    /**
     * 是否启用MCP服务
     */
    private boolean enabled = true;

    /**
     * 传输类型: sse, stdio, http
     */
    private TransportType transportType = TransportType.SSE;

    /**
     * 服务器信息配置
     */
    private ServerInfo serverInfo = new ServerInfo();

    /**
     * SSE传输配置
     */
    private SseConfig sse = new SseConfig();

    /**
     * HTTP传输配置
     */
    private HttpConfig http = new HttpConfig();

    /**
     * 服务器能力配置
     */
    private Capabilities capabilities = new Capabilities();

    /**
     * 多个MCP服务配置
     */
    private Map<String, McpServerConfig> servers = new HashMap<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public ServerInfo getServerInfo() {
        return serverInfo;
    }

    public void setServerInfo(ServerInfo serverInfo) {
        this.serverInfo = serverInfo;
    }

    public SseConfig getSse() {
        return sse;
    }

    public void setSse(SseConfig sse) {
        this.sse = sse;
    }

    public HttpConfig getHttp() {
        return http;
    }

    public void setHttp(HttpConfig http) {
        this.http = http;
    }

    public Capabilities getCapabilities() {
        return capabilities;
    }

    public void setCapabilities(Capabilities capabilities) {
        this.capabilities = capabilities;
    }

    public Map<String, McpServerConfig> getServers() {
        return servers;
    }

    public void setServers(Map<String, McpServerConfig> servers) {
        this.servers = servers;
    }

    /**
     * 传输类型枚举
     */
    public enum TransportType {
        SSE,
        STDIO,
        HTTP
    }

    /**
     * 服务器信息
     */
    public static class ServerInfo {
        private String name = "MCP Server";
        private String version = "1.0.0";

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
    }

    /**
     * SSE配置
     */
    public static class SseConfig {
        private String messageEndpoint = "/mcp/message";
        private String basePath = "/mcp";

        public String getMessageEndpoint() {
            return messageEndpoint;
        }

        public void setMessageEndpoint(String messageEndpoint) {
            this.messageEndpoint = messageEndpoint;
        }

        public String getBasePath() {
            return basePath;
        }

        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }
    }

    /**
     * HTTP配置
     */
    public static class HttpConfig {
        private String endpoint = "/mcp/http";
        private int timeout = 30000;

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public int getTimeout() {
            return timeout;
        }

        public void setTimeout(int timeout) {
            this.timeout = timeout;
        }
    }

    /**
     * 服务器能力配置
     */
    public static class Capabilities {
        private boolean tools = true;
        private boolean resources = false;
        private boolean prompts = false;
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

    /**
     * 单个MCP服务配置
     */
    public static class McpServerConfig {
        private boolean enabled = true;
        private String name;
        private String version = "1.0.0";
        private TransportType transportType;
        private SseConfig sse;
        private HttpConfig http;
        private Capabilities capabilities;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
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

        public TransportType getTransportType() {
            return transportType;
        }

        public void setTransportType(TransportType transportType) {
            this.transportType = transportType;
        }

        public SseConfig getSse() {
            return sse;
        }

        public void setSse(SseConfig sse) {
            this.sse = sse;
        }

        public HttpConfig getHttp() {
            return http;
        }

        public void setHttp(HttpConfig http) {
            this.http = http;
        }

        public Capabilities getCapabilities() {
            return capabilities;
        }

        public void setCapabilities(Capabilities capabilities) {
            this.capabilities = capabilities;
        }
    }
}
