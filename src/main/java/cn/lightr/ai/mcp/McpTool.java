package cn.lightr.ai.mcp;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * @author Lightr
 * @Description MCP 工具定义
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpTool {

    /**
     * 工具名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 工具描述
     */
    @JsonProperty("description")
    private String description;

    /**
     * 输入 schema
     */
    @JsonProperty("inputSchema")
    private Map<String, Object> inputSchema;

    /**
     * 所属服务器 ID
     */
    @JsonProperty("serverId")
    private String serverId;
}
