package cn.lightr.ai.mcp;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * @Description MCP 资源定义
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpResource {

    /**
     * 资源 URI
     */
    @JsonProperty("uri")
    private String uri;

    /**
     * 资源名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 资源描述
     */
    @JsonProperty("description")
    private String description;

    /**
     * MIME 类型
     */
    @JsonProperty("mimeType")
    private String mimeType;

    /**
     * 所属服务器 ID
     */
    @JsonProperty("serverId")
    private String serverId;
}
