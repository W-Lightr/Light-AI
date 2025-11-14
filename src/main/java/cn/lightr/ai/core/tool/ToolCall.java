package cn.lightr.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * @Description 工具调用类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolCall {

    /**
     * 工具调用 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 工具类型,通常是 "function"
     */
    @JsonProperty("type")
    @Builder.Default
    private String type = "function";

    /**
     * 函数调用信息
     */
    @JsonProperty("function")
    private FunctionCall function;
}
