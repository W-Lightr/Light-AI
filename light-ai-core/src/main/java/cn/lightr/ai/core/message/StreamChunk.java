package cn.lightr.ai.core.message;

import cn.lightr.ai.core.constants.StringConstants;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 流式响应块（兼容 OpenAI 格式）
 * 对应 OpenAI 的 ChatCompletionChunk 格式
 *
 * @author Lightr
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StreamChunk {

    /**
     * 唯一标识符
     * OpenAI: id (e.g., "chatcmpl-123")
     */
    private String id;

    /**
     * 对象类型
     * OpenAI: object = "chat.completion.chunk"
     */
    private String object;

    /**
     * 创建时间戳（Unix 时间戳）
     * OpenAI: created
     */
    private Long created;

    /**
     * 使用的模型
     * OpenAI: model (e.g., "gpt-3.5-turbo")
     */
    private String model;

    /**
     * 系统指纹（可选）
     * OpenAI: system_fingerprint
     */
    @JsonProperty("system_fingerprint")
    private String systemFingerprint;

    /**
     * 选择列表（通常只有一个）
     * OpenAI: choices
     */
    private List<Choice> choices;

    /**
     * 使用情况（仅最后一块）
     * OpenAI: usage
     */
    private Usage usage;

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
         * OpenAI: index
         */
        private Integer index;

        /**
         * 增量消息
         * OpenAI: delta
         */
        private Delta delta;

        /**
         * 日志概率（可选）
         * OpenAI: logprobs
         */
        @JsonInclude(JsonInclude.Include.ALWAYS)
        private Object logprobs;

        /**
         * 完成原因（仅最后一块）
         * OpenAI: finish_reason (stop, length, content_filter, tool_calls, null)
         */
        @JsonProperty("finish_reason")
        @JsonInclude(JsonInclude.Include.ALWAYS)
        private String finishReason;
    }

    /**
     * Delta 对象（增量内容）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Delta {
        /**
         * 角色（仅第一块）
         * OpenAI: role (assistant, user, system, tool)
         */
        private String role;

        /**
         * 内容增量
         * OpenAI: content
         */
        @JsonInclude(JsonInclude.Include.ALWAYS)
        private String content;

        /**
         * 工具调用（可选）
         * OpenAI: tool_calls
         */
        @JsonProperty("tool_calls")
        private List<ToolCall> toolCalls;

        /**
         * 推理内容
         */
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonProperty("reasoning_content")
        private String reasoningContent;

        /**
         * 函数调用（已废弃，用 tool_calls 代替）
         * OpenAI: function_call (deprecated)
         */
        @JsonProperty("function_call")
        @Deprecated
        private Object functionCall;
    }

    /**
     * 工具调用对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ToolCall {
        /**
         * 工具调用索引
         */
        private Integer index;

        /**
         * 工具调用 ID
         */
        private String id;

        /**
         * 类型（通常是 "function"）
         */
        private String type;

        /**
         * 函数信息
         */
        private Function function;
    }

    /**
     * 函数对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Function {
        /**
         * 函数名称
         */
        private String name;

        /**
         * 函数参数（JSON 字符串）
         */
        private String arguments;
    }

    /**
     * 使用情况对象
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Usage {
        /**
         * 提示词令牌数
         */
        @JsonProperty("prompt_tokens")
        private Integer promptTokens;

        /**
         * 完成令牌数
         */
        @JsonProperty("completion_tokens")
        private Integer completionTokens;

        /**
         * 总令牌数
         */
        @JsonProperty("total_tokens")
        private Integer totalTokens;

        /**
         * 完成令牌详情（可选）
         */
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
        /**
         * 推理令牌数（o1 模型）
         */
        @JsonProperty("reasoning_tokens")
        private Integer reasoningTokens;
    }

    // ============ 便捷构建方法 ============

    /**
     * 创建内容块
     */
    public static StreamChunk content(String id, String model, String content, Integer index) {
        return StreamChunk.builder()
                .id(id)
                .object("chat.completion.chunk")
                .created(System.currentTimeMillis() / 1000)
                .model(model)
                .choices(List.of(
                        Choice.builder()
                                .index(index != null ? index : 0)
                                .delta(Delta.builder()
                                        .content(content)
                                        .role(StringConstants.Role.ASSISTANT)
                                        .build())
                                .build()
                ))
                .build();
    }

    /**
     * 创建推理块（o1/o3 模型）
     */
    public static StreamChunk reasoning(String id, String model, String reasoning, Integer index) {
        return StreamChunk.builder()
                .id(id)
                .object("chat.completion.chunk")
                .created(System.currentTimeMillis() / 1000)
                .model(model)
                .choices(List.of(
                        Choice.builder()
                                .index(index != null ? index : 0)
                                .delta(Delta.builder()
                                        .reasoningContent(reasoning)
                                        .role(StringConstants.Role.ASSISTANT)
                                        .build())
                                .build()
                ))
                .build();
    }

    /**
     * 创建完成块
     */
    public static StreamChunk done(String id, String model, String finishReason, Usage usage) {
        return StreamChunk.builder()
                .id(id)
                .object("chat.completion.chunk")
                .created(System.currentTimeMillis() / 1000)
                .model(model)
                .choices(List.of(
                        Choice.builder()
                                .index(0)
                                .delta(Delta.builder().build())
                                .finishReason(finishReason != null ? finishReason : StringConstants.FinishReason.STOP)
                                .build()
                ))
                .usage(usage)
                .build();
    }

    /**
     * 创建第一块（包含角色）
     */
    public static StreamChunk first(String id, String model, String role) {
        return StreamChunk.builder()
                .id(id)
                .object("chat.completion.chunk")
                .created(System.currentTimeMillis() / 1000)
                .model(model)
                .choices(List.of(
                        Choice.builder()
                                .index(0)
                                .delta(Delta.builder()
                                        .role(role != null ? role : MessageRole.ASSISTANT.getValue())
                                        .build())
                                .build()
                ))
                .build();
    }

    // ============ 辅助方法 ============

    /**
     * 是否有内容
     */
    @JsonIgnore
    public boolean hasContent() {
        if (choices == null || choices.isEmpty()) {
            return false;
        }
        Delta delta = choices.get(0).getDelta();
        if (delta == null) {
            return false;
        }
        return (delta.getContent() != null && !delta.getContent().isEmpty()) ||
               (delta.getReasoningContent() != null && !delta.getReasoningContent().isEmpty());
    }

    /**
     * 获取内容
     */
    @JsonIgnore
    public String getContent() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Delta delta = choices.get(0).getDelta();
        return delta != null ? delta.getContent() : null;
    }

    /**
     * 获取推理内容
     */
    @JsonIgnore
    public String getReasoning() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        Delta delta = choices.get(0).getDelta();
        return delta != null ? delta.getReasoningContent() : null;
    }

    /**
     * 获取完成原因
     */
    @JsonIgnore
    public String getFinishReason() {
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        return choices.get(0).getFinishReason();
    }

    /**
     * 是否为最后一块
     */
    @JsonIgnore
    public boolean isLast() {
        String finishReason = getFinishReason();
        return finishReason != null && !finishReason.isEmpty();
    }

    /**
     * 是否为推理块
     */
    @JsonIgnore
    public boolean isReasoningBlock() {
        String reasoning = getReasoning();
        return reasoning != null && !reasoning.isEmpty();
    }
}
