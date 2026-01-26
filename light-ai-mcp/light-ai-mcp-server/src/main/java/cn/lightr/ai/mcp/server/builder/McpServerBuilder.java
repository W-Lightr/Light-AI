package cn.lightr.ai.mcp.server.builder;

import cn.lightr.ai.mcp.server.config.McpServerProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP服务器构建器 - 支持函数式配置
 *
 * @author Lightr
 */
public class McpServerBuilder {

    private final McpServerProperties.McpServerConfig config;
    private final List<Object> toolBeans;

    private McpServerBuilder() {
        this.config = new McpServerProperties.McpServerConfig();
        this.toolBeans = new ArrayList<>();
        // 设置默认值
        this.config.setEnabled(true);
        this.config.setVersion("1.0.0");
        this.config.setTransportType(McpServerProperties.TransportType.SSE);
        this.config.setCapabilities(new McpServerProperties.Capabilities());
    }

    /**
     * 创建构建器
     */
    public static McpServerBuilder create() {
        return new McpServerBuilder();
    }

    /**
     * 设置服务名称
     */
    public McpServerBuilder name(String name) {
        this.config.setName(name);
        return this;
    }

    /**
     * 设置服务版本
     */
    public McpServerBuilder version(String version) {
        this.config.setVersion(version);
        return this;
    }

    /**
     * 设置传输类型
     */
    public McpServerBuilder transportType(McpServerProperties.TransportType type) {
        this.config.setTransportType(type);
        return this;
    }

    /**
     * 设置SSE配置
     */
    public McpServerBuilder sseConfig(McpServerProperties.SseConfig sseConfig) {
        this.config.setSse(sseConfig);
        return this;
    }

    /**
     * 设置SSE端点
     */
    public McpServerBuilder sseEndpoint(String endpoint) {
        if (this.config.getSse() == null) {
            this.config.setSse(new McpServerProperties.SseConfig());
        }
        this.config.getSse().setMessageEndpoint(endpoint);
        return this;
    }

    /**
     * 设置HTTP配置
     */
    public McpServerBuilder httpConfig(McpServerProperties.HttpConfig httpConfig) {
        this.config.setHttp(httpConfig);
        return this;
    }

    /**
     * 启用工具能力
     */
    public McpServerBuilder enableTools(boolean enabled) {
        this.config.getCapabilities().setTools(enabled);
        return this;
    }

    /**
     * 启用资源能力
     */
    public McpServerBuilder enableResources(boolean enabled) {
        this.config.getCapabilities().setResources(enabled);
        return this;
    }

    /**
     * 启用提示能力
     */
    public McpServerBuilder enablePrompts(boolean enabled) {
        this.config.getCapabilities().setPrompts(enabled);
        return this;
    }

    /**
     * 启用日志能力
     */
    public McpServerBuilder enableLogging(boolean enabled) {
        this.config.getCapabilities().setLogging(enabled);
        return this;
    }

    /**
     * 添加工具Bean
     */
    public McpServerBuilder addToolBean(Object toolBean) {
        this.toolBeans.add(toolBean);
        return this;
    }

    /**
     * 添加多个工具Bean
     */
    public McpServerBuilder addToolBeans(Object... beans) {
        for (Object bean : beans) {
            this.toolBeans.add(bean);
        }
        return this;
    }

    /**
     * 构建配置
     */
    public McpServerProperties.McpServerConfig buildConfig() {
        if (config.getName() == null) {
            throw new IllegalStateException("Server name is required");
        }
        return config;
    }

    /**
     * 获取工具Beans
     */
    public Object[] getToolBeans() {
        return toolBeans.toArray(new Object[0]);
    }
}
