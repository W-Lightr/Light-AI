package cn.lightr.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Lightr
 * @Description 工具定义类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolDefinition {

    /**
     * 工具类型
     */
    @JsonProperty("type")
    @Builder.Default
    private String type = "function";

    /**
     * 函数定义
     */
    @JsonProperty("function")
    private FunctionDefinition function;
}
