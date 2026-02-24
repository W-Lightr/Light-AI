package cn.lightr.ai.core.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Lightr
 * @Description 工具执行器 管理和执行 Spring AI ToolCallback
 */
@Slf4j
public class ToolExecutor {

    /**
     * 注册的工具回调 Map<toolName, ToolCallback>
     */
    private final Map<String, ToolCallback> toolCallbacks = new ConcurrentHashMap<>();

    /**
     * 注册工具
     */
    public void registerTool(ToolCallback toolCallback) {
        String name = toolCallback.getToolDefinition().name();
        toolCallbacks.put(name, toolCallback);
        log.debug("注册工具: {}", name);
    }

    /**
     * 执行工具（通过 ToolCall 触发）
     */
    public Object executeTool(ToolCall toolCall) {
        try {
            FunctionCall functionCall = toolCall.getFunction();
            String functionName = functionCall.getName();

            ToolCallback callback = toolCallbacks.get(functionName);
            if (callback == null) {
                log.error("未找到工具: {}", functionName);
                return Map.of("error", "Tool not found: " + functionName);
            }

            String arguments = functionCall.getArguments();
            log.debug("执行工具: {} with args: {}", functionName, arguments);

            return callback.call(arguments);
        } catch (Exception e) {
            log.error("执行工具失败", e);
            return Map.of("error", "Tool execution failed: " + e.getMessage());
        }
    }

    /**
     * 获取所有工具回调
     */
    public List<ToolCallback> getAllToolCallbacks() {
        return new ArrayList<>(toolCallbacks.values());
    }

    /**
     * 检查工具是否存在
     */
    public boolean hasTool(String name) {
        return toolCallbacks.containsKey(name);
    }

    /**
     * 注销工具
     */
    public void unregisterTool(String name) {
        toolCallbacks.remove(name);
        log.debug("注销工具: {}", name);
    }
}
