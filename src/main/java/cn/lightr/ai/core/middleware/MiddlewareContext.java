package cn.lightr.ai.core.middleware;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.tool.ToolDefinition;
import lombok.Builder;
import lombok.Data;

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
     * 工具列表
     */
    private List<ToolDefinition> tools;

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
