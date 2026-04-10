package cn.lightr.ai.core.middleware;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.message.ReqMessage;
import lombok.Builder;
import lombok.Data;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Lightr
 * @Description 中间件上下文 携带请求过程中的所有数据
 */
@Data
@Builder
public class MiddlewareContext {

    /**
     * Provider 配置
     */
    private ProviderConfig providerConfig;

    /**
     * 消息列表
     */
    private List<ReqMessage> messages;

    /**
     * 系统提示词
     */
    private String systemPrompt;

    /**
     * 模型名称
     */
    private String model;

    /**
     * 温度参数
     */
    private Double temperature;

    /**
     * 最大 token 数
     */
    private Integer maxTokens;

    /**
     * 是否流式响应
     */
    @Builder.Default
    private Boolean stream = false;

    /**
     * 是否思考
     */
    private Boolean thinking;

    /**
     * 额外参数
     */
    @Builder.Default
    private Map<String, Object> extraBody = new HashMap<>();

    /**
     * 额外参数 自定义
     */
    @Builder.Default
    private Map<String, Object> extraArgs = new HashMap<>();

    /**
     * AI 工具回调列表
     */
    private List<ToolCallback> toolCallbacks;

    /**
     * AI 工具上下文
     */
    private ToolContext toolContext;

    /**
     * 是否启用内部工具执行
     * false 表示 Spring AI 不会自动执行工具，由调用方手动控制
     * true 表示 Spring AI 会自动执行工具调用循环
     * 默认为 false
     */
    @Builder.Default
    private Boolean internalToolExecutionEnabled = false;

    /**
     * 请求元数据
     */
    private Map<String, Object> metadata;

    /**
     * 添加额外参数
     */
    public void putExtra(String key, Object value) {
        if (extraBody == null) {
            extraBody = new HashMap<>();
        }
        extraBody.put(key, value);
    }

    /**
     * 获取额外参数
     */
    @SuppressWarnings("unchecked")
    public <T> T getExtra(String key) {
        return extraBody != null ? (T) extraBody.get(key) : null;
    }
}
