package cn.lightr.ai.core.tool;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * @author Lightr
 * @Description 函数调用类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FunctionCall {

    /**
     * 函数名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * 函数参数(JSON 字符串)
     */
    @JsonProperty("arguments")
    private String arguments;

    /**
     * 解析参数为 Map
     */
    public Map<String, Object> parseArguments() throws JsonProcessingException {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readValue(arguments, Map.class);
    }

    /**
     * 从 Map 设置参数
     */
    public void setArgumentsFromMap(Map<String, Object> args) throws JsonProcessingException {
        ObjectMapper mapper = new ObjectMapper();
        this.arguments = mapper.writeValueAsString(args);
    }
}
