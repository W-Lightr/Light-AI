package cn.lightr.ai.core.message;

import cn.lightr.ai.core.tool.ToolCall;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 聊天消息类
 * 对应 TypeScript 的 Message 接口
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {

    /**
     * 消息 ID
     */
    @JsonProperty("id")
    private String id;

    /**
     * 消息角色: user, assistant, system, tool
     */
    @JsonProperty("role")
    private MessageRole role;

    /**
     * 消息内容
     */
    @JsonProperty("content")
    private String content;

    /**
     * 消息名称(可选,用于多用户对话)
     */
    @JsonProperty("name")
    private String name;

    /**
     * 工具调用列表
     */
    @JsonProperty("toolCalls")
    private List<ToolCall> toolCalls;

    /**
     * 工具调用 ID (当 role 为 tool 时使用)
     */
    @JsonProperty("toolCallId")
    private String toolCallId;

    /**
     * 附件列表(图片、文件等)
     */
    @JsonProperty("attachments")
    private List<MessageAttachment> attachments;

    /**
     * 创建时间
     */
    @JsonProperty("createdAt")
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * 更新时间
     */
    @JsonProperty("updatedAt")
    private Instant updatedAt;

    /**
     * Token 使用统计
     */
    @JsonProperty("usage")
    private TokenUsage usage;

    /**
     * 完成原因: stop, length, tool_calls, content_filter
     */
    @JsonProperty("finishReason")
    private String finishReason;

    /**
     * 元数据
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;

    /**
     * 是否是用户消息
     */
    public boolean isUser() {
        return MessageRole.USER.equals(role);
    }

    /**
     * 是否是助手消息
     */
    public boolean isAssistant() {
        return MessageRole.ASSISTANT.equals(role);
    }

    /**
     * 是否是系统消息
     */
    public boolean isSystem() {
        return MessageRole.SYSTEM.equals(role);
    }

    /**
     * 是否是工具消息
     */
    public boolean isTool() {
        return MessageRole.TOOL.equals(role);
    }

    /**
     * 是否包含工具调用
     */
    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
