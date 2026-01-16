package cn.lightr.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * @author Lightr
 * @Description 函数定义类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FunctionDefinition {

    /**
     * 函数名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 函数描述
     */
    @JsonProperty("description")
    private String description;

    /**
     * 参数 schema (JSON Schema 格式)
     */
    @JsonProperty("parameters")
    private Map<String, Object> parameters;

    /**
     * 是否严格模式
     */
    @JsonProperty("strict")
    @Builder.Default
    private Boolean strict = false;
}
