package cn.lightr.ai.core.client;

import cn.lightr.ai.core.message.ReqMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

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
     * 是否思考
     */
    private Boolean thinking;


    /**
     * AI 工具回调列表
     * 用于注册可执行的工具函数
     */
    private List<ToolCallback> toolCallbacks;

    /**
     * AI 工具上下文
     * 用于在工具执行时传递上下文信息
     */
    private ToolContext toolContext;

    /**
     * 是否启用内部工具执行
     * false 表示 Spring AI 不会自动执行工具，由调用方手动控制
     * true 表示 Spring AI 会自动执行工具调用循环
     * 默认为 false，让 Agent 手动控制工具执行
     */
    @Builder.Default
    private Boolean internalToolExecutionEnabled = false;

    /**
     * 元数据
     * 用于传递额外的请求元数据
     */
    private Map<String, Object> metadata;

    /**
     * 会话ID (用于Chat Memory)
     * 用于标识和管理对话历史
     */
    private String conversationId;

    /**
     * 上下文消息数量限制 (用于Chat Memory)
     * 如果设置，将覆盖配置文件中的默认值
     * null 表示使用配置文件的默认值
     */
    private Integer contextMaxMessages;

    /**
     * 上下文 Token 数量限制 (用于Chat Memory)
     * 如果设置，将覆盖配置文件中的默认值
     * null 表示使用配置文件的默认值
     */
    private Integer contextMaxTokens;

    // ==================== 额外参数 ====================

    /**
     * 额外参数body
     */
    private Map<String, Object> extraBody;

    /**
     * 额外参数 引擎自定义
     */
    private Map<String, Object> extraArgs;
}
