package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.tool.ToolDefinition;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 引擎聊天请求
 * 统一的请求格式,不依赖任何特定AI框架
 *
 * @author Lightr
 */
@Data
@Builder
public class EngineChatRequest {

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
     * 温度参数 (0.0 - 2.0)
     */
    @Builder.Default
    private Double temperature = 0.7;

    /**
     * 最大令牌数
     */
    @Builder.Default
    private Integer maxTokens = 0;

    /**
     * Top P 参数
     */
    @Builder.Default
    private Double topP = 1.0;

    /**
     * 频率惩罚 (-2.0 - 2.0)
     */
    @Builder.Default
    private Double frequencyPenalty = 0.0;

    /**
     * 存在惩罚 (-2.0 - 2.0)
     */
    @Builder.Default
    private Double presencePenalty = 0.0;

    /**
     * 停止序列
     */
    private List<String> stop;

    /**
     * 工具定义列表
     */
    private List<ToolDefinition> tools;

    /**
     * 是否流式响应
     */
    @Builder.Default
    private Boolean stream = false;

    /**
     * 用户ID (用于跟踪)
     */
    private String user;

    /**
     * 额外参数 (引擎特定的参数)
     */
    private Map<String, Object> extraArgs;

    /**
     * 额外参数 (引擎特定的参数)
     */
    private Map<String, Object> extraBody;
    /**
     * 是否思考
     */
    @Builder.Default
    private Boolean thinking = false;
}
