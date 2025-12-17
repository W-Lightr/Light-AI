package cn.lightr.ai.core.client;

import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.tool.ToolDefinition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * @author Lightr
 * @Description 聊天请求类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {

    /**
     * Provider ID
     */
    private String providerId;

    /**
     * 模型名称
     */
    private String model;

    /**
     * 系统提示词
     */
    private String systemPrompt;

    /**
     * 消息列表
     */
    private List<ReqMessage> messages;

    /**
     * 温度参数 (0.0-2.0)
     */
    @Builder.Default
    private Double temperature = 0.7;

    /**
     * 最大 token 数
     */
    @Builder.Default
    private Integer maxTokens = 0;

    /**
     * Top P
     */
    private Double topP;

    /**
     * 频率惩罚
     */
    private Double frequencyPenalty;

    /**
     * 存在惩罚
     */
    private Double presencePenalty;

    /**
     * 停止词列表
     */
    private List<String> stop;

    /**
     * 工具列表
     */
    private List<ToolDefinition> tools;

    /**
     * 工具选择策略
     */
    private String toolChoice;

    /**
     * 是否思考
     */
    private Boolean thinking;

    /**
     * 额外参数body
     */
    private Map<String, Object> extraBody;
    /**
     * 额外参数 引擎自定义
     */
    private Map<String, Object> extraArgs;
}
