package cn.lightr.ai.mcp;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * @author Lightr
 * @Description MCP 服务器配置
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpServer {

    /**
     * 服务器 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 服务器名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 服务器类型: stdio, sse
     */
    @JsonProperty("type")
    private String type;

    /**
     * 命令 (for stdio)
     */
    @JsonProperty("command")
    private String command;

    /**
     * 参数列表
     */
    @JsonProperty("args")
    private List<String> args;

    /**
     * 环境变量
     */
    @JsonProperty("env")
    private Map<String, String> env;

    /**
     * SSE URL (for sse)
     */
    @JsonProperty("url")
    private String url;

    /**
     * 是否启用
     */
    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = true;

    /**
     * 自动启动
     */
    @JsonProperty("autoStart")
    @Builder.Default
    private Boolean autoStart = true;

    /**
     * 超时时间(毫秒)
     */
    @JsonProperty("timeout")
    @Builder.Default
    private Integer timeout = 30000;
}

