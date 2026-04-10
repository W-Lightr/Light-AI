package cn.lightr.ai.core.message;

import cn.lightr.ai.core.constants.StringConstants;
import cn.lightr.ai.core.tool.ToolCall;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * OpenAI 兼容的聊天消息/响应类
 * 同时支持作为请求消息和响应消息使用
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessage {

    // ============ OpenAI 响应格式字段 ============

    /**
     * 唯一标识符 (响应时使用)
     * OpenAI: id (e.g., "chatcmpl-123")
     */
    @JsonProperty("id")
    private String id;

    /**
     * 对象类型 (响应时使用)
     * OpenAI: object = "chat.completion"
     */
    @JsonProperty("object")
    @Builder.Default
    private String object = "chat.completion";

    /**
     * 创建时间戳 (响应时使用,Unix 时间戳,秒)
     * OpenAI: created
     */
    @JsonProperty("created")
    private Long created;

    /**
     * 使用的模型 (响应时使用)
     * OpenAI: model
     */
    @JsonProperty("model")
    private String model;

    /**
     * 系统指纹 (可选,响应时使用)
     * OpenAI: system_fingerprint
     */
    @JsonProperty("system_fingerprint")
    private String systemFingerprint;

    /**
     * 选择列表 (响应时使用)
     * OpenAI: choices
     */
    @JsonProperty("choices")
    private List<Choice> choices;

    /**
     * 使用情况 (响应时使用)
     * OpenAI: usage
     */
    @JsonProperty("usage")
    private Usage usage;

    // ============ 简化字段(用于请求或内部使用) ============

    /**
     * 消息角色 (请求时使用)
     */
    @JsonIgnore
    private MessageRole role;

    /**
     * 消息内容 (请求时使用)
     */
    // @JsonIgnore
    // private String content;

    /**
     * 消息名称(可选,用于多用户对话)
     */
    @JsonIgnore
    private String name;

    /**
     * 创建时间 (内部使用)
     */
    @JsonIgnore
    private Instant createdAt;

    /**
     * 更新时间
     */
    @JsonIgnore
    private Instant updatedAt;



    // ============ OpenAI 响应格式内部类 ============

    /**
     * Choice 对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Choice {
        /**
         * 选择索引
         */
        @JsonProperty("index")
        @Builder.Default
        private Integer index = 0;

        /**
         * 消息内容
         */
        @JsonProperty("message")
        private Message message;

        /**
         * 日志概率（可选）
         */
        @JsonProperty("logprobs")
        private Object logprobs;

        /**
         * 完成原因
         */
        @JsonProperty("finish_reason")
        private String finishReason;
    }

    /**
     * Message 对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Message {
        /**
         * 角色
         */
        @JsonProperty("role")
        private String role;

        /**
         * 内容
         */
        @JsonProperty("content")
        private String content;

        /**
         * 工具调用
         */
        @JsonProperty("tool_calls")
        private List<ToolCall> toolCalls;

        /**
         * 推理内容
         */
        @JsonProperty("reasoning_content")
        private String reasoningContent;

        /**
         * 函数调用（已废弃）
         */
        @JsonProperty("function_call")
        @Deprecated
        private Object functionCall;
    }

    /**
     * Usage 对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Usage {
        @JsonProperty("prompt_tokens")
        private Integer promptTokens;

        @JsonProperty("completion_tokens")
        private Integer completionTokens;

        @JsonProperty("total_tokens")
        private Integer totalTokens;

        @JsonProperty("completion_tokens_details")
        private CompletionTokensDetails completionTokensDetails;
    }

    /**
     * 完成令牌详情
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CompletionTokensDetails {
        @JsonProperty("reasoning_tokens")
        private Integer reasoningTokens;
    }


    /**
     * 从简单字段创建 OpenAI 格式响应
     */
    public static ChatMessage createResponse(String id, String model, String role, String content, String finishReason, TokenUsage tokenUsage) {
        return createResponse(id, model, role, content, null, finishReason, tokenUsage);
    }

    /**
     * 从简单字段创建 OpenAI 格式响应（包含推理内容）
     */
    public static ChatMessage createResponse(String id, String model, String role, String content, String reasoningContent, String finishReason, TokenUsage tokenUsage) {
        // 构建 Message
        Message message = Message.builder()
                .role(role)
                .content(content)
                .reasoningContent(reasoningContent)
                .build();

        // 构建 Choice
        Choice choice = Choice.builder()
                .index(0)
                .message(message)
                .finishReason(finishReason != null ? finishReason : StringConstants.FinishReason.STOP)
                .build();

        // 构建 Usage
        Usage usage = null;
        if (tokenUsage != null) {
            usage = Usage.builder()
                    .promptTokens(tokenUsage.getPromptTokens())
                    .completionTokens(tokenUsage.getCompletionTokens())
                    .totalTokens(tokenUsage.getTotalTokens())
                    .build();

            if (tokenUsage.getCompletionTokens() != null && tokenUsage.getCompletionTokens() > 0) {
                usage.setCompletionTokensDetails(
                        CompletionTokensDetails.builder()
                                .reasoningTokens(tokenUsage.getCompletionTokens())
                                .build()
                );
            }
        }

        // 构建 ChatMessage
        return ChatMessage.builder()
                .id(id)
                .object("chat.completion")
                .created(System.currentTimeMillis() / 1000)
                .model(model)
                .choices(List.of(choice))
                .usage(usage)
                .build();
    }

    // ============ 便捷方法 ============

    /**
     * 获取内容（从第一个 choice 的 message 中提取）
     */
    @JsonIgnore
    public String getContent() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Message msg = choices.get(0).getMessage();
        return msg != null ? msg.getContent() : null;
    }

    /**
     * 获取工具调用列表（从第一个 choice 的 message 中提取）
     */
    @JsonIgnore
    public List<ToolCall> getToolCalls() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Message msg = choices.get(0).getMessage();
        return msg != null ? msg.getToolCalls() : null;
    }

    /**
     * 获取推理内容（从第一个 choice 的 message 中提取）
     */
    @JsonIgnore
    public String getReasoningContent() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Message msg = choices.get(0).getMessage();
        return msg != null ? msg.getReasoningContent() : null;
    }

    /**
     * 获取完成原因（从第一个 choice 中提取）
     */
    @JsonIgnore
    public String getFinishReason() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        return choices.get(0).getFinishReason();
    }
}
