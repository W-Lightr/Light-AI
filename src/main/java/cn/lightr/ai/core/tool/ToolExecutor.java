package cn.lightr.ai.core.tool;

import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
/**
 * @author Lightr
 * @Description 工具执行器 管理和执行工具函数
 */
@Slf4j
@Component
public class ToolExecutor {

    /**
     * 注册的工具函数 Map<functionName, executor>
     */
    private final Map<String, Function<Map<String, Object>, Object>> tools = new ConcurrentHashMap<>();

    /**
     * 注册的工具定义
     */
    private final Map<String, ToolDefinition> definitions = new ConcurrentHashMap<>();

    /**
     * 注册工具
     */
    public void registerTool(ToolDefinition definition, Function<Map<String, Object>, Object> executor) {
        String name = definition.getFunction().getName();
        definitions.put(name, definition);
        tools.put(name, executor);
        log.info("注册工具: {}", name);
    }

    /**
     * 执行工具
     */
    public Object executeTool(ToolCall toolCall) {
        try {
            FunctionCall functionCall = toolCall.getFunction();
            String functionName = functionCall.getName();

            Function<Map<String, Object>, Object> executor = tools.get(functionName);
            if (executor == null) {
                log.error("未找到工具: {}", functionName);
                return Map.of("error", "Tool not found: " + functionName);
            }

            Map<String, Object> args = functionCall.parseArguments();
            log.debug("执行工具: {} with args: {}", functionName, args);

            return executor.apply(args);
        } catch (JsonProcessingException e) {
            log.error("解析工具参数失败", e);
            return Map.of("error", "Failed to parse arguments: " + e.getMessage());
        } catch (Exception e) {
            log.error("执行工具失败", e);
            return Map.of("error", "Tool execution failed: " + e.getMessage());
        }
    }

    /**
     * 获取所有工具定义
     */
    public java.util.List<ToolDefinition> getAllDefinitions() {
        return new java.util.ArrayList<>(definitions.values());
    }

    /**
     * 检查工具是否存在
     */
    public boolean hasTool(String name) {
        return tools.containsKey(name);
    }

    /**
     * 注销工具
     */
    public void unregisterTool(String name) {
        tools.remove(name);
        definitions.remove(name);
        log.info("注销工具: {}", name);
    }
}
