package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.constants.ReasoningConstants;
import cn.lightr.ai.core.engine.EngineChatRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;
import org.springframework.ai.zhipuai.api.ZhiPuAiApi;

/**
 * ChatOptions构建器
 * 根据不同的ChatModel类型构建对应的ChatOptions
 * 支持运行时参数覆盖，以及 Spring AI ToolCallback 工具调用注入
 *
 * @author Lightr
 */
@Slf4j
public class ChatOptionsBuilder {

    /**
     * 根据ChatModel类型和请求参数构建ChatOptions
     * <p>OpenAiChatOptions / ZhiPuAiChatOptions 均已实现 ToolCallingChatOptions，
     * 其 builder 原生支持 internalToolExecutionEnabled / toolCallbacks / toolContext，
     * 因此直接在具体 builder 中构建完整运行时参数，避免工具调用分支丢弃 model 等运行时参数。
     *
     * @param chatModel ChatModel实例
     * @param request   引擎请求
     * @return 对应的ChatOptions实例
     */
    public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
        if (chatModel == null) {
            return null;
        }

        if (chatModel instanceof OpenAiChatModel) {
            return buildOpenAiChatOptions(request);
        } else if (chatModel instanceof ZhiPuAiChatModel) {
            return buildZhiPuAiChatOptions(request);
        } else {
            log.warn("未知的ChatModel类型: {}, 使用OpenAI兼容模式", chatModel.getClass().getName());
            return buildOpenAiChatOptions(request);
        }
    }

    /**
     * 是否携带工具调用参数
     */
    private boolean hasToolCalling(EngineChatRequest request) {
        return (request.getToolCallbacks() != null && !request.getToolCallbacks().isEmpty())
                || request.getToolContext() != null
                || (request.getMetadata() != null && !request.getMetadata().isEmpty());
    }

    /**
     * 构建OpenAI ChatOptions
     * <p>有工具调用时使用 {@link OpenAiChatOptions} 原生的 toolCallbacks 方法注入，
     * 无工具调用时返回普通 {@link OpenAiChatOptions}，两者均为完整参数构建。
     */
    private ChatOptions buildOpenAiChatOptions(EngineChatRequest request) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder();

        // 模型名称（运行时可覆盖）
        if (request.getModel() != null && !request.getModel().isEmpty()) {
            builder.model(request.getModel());
        }

        // 温度参数
        if (request.getTemperature() != null) {
            builder.temperature(request.getTemperature());
        }

        // 最大Token数（1.1.0 已弃用 maxTokens，使用 maxCompletionTokens）
        if (request.getMaxTokens() != null && request.getMaxTokens() != 0) {
            builder.maxCompletionTokens(request.getMaxTokens());
        }

        // Top P
        if (request.getTopP() != null) {
            builder.topP(request.getTopP());
        }

        // 频率惩罚
        if (request.getFrequencyPenalty() != null) {
            builder.frequencyPenalty(request.getFrequencyPenalty());
        }

        // 存在惩罚
        if (request.getPresencePenalty() != null) {
            builder.presencePenalty(request.getPresencePenalty());
        }

        // 停止序列
        if (request.getStop() != null && !request.getStop().isEmpty()) {
            builder.stop(request.getStop());
        }

        // 用户ID（帮助 OpenAI 监控和检测滥用行为）
        if (request.getUser() != null) {
            builder.user(request.getUser());
        }

        // 思考参数（OpenAI o1/o3 模型）
        if (Boolean.TRUE.equals(request.getThinking())) {
            // 设置默认推理努力程度为 medium
            // 从 extraBody 中读取自定义值（如果存在）
            String reasoningEffort = ReasoningConstants.OpenAI.EFFORT_MEDIUM;;
            //spring ai 1.1.2 不支持
            // String reasoningSummary = ReasoningConstants.OpenAI.SUMMARY_CONCISE;

            if (request.getExtraBody() != null && !request.getExtraBody().isEmpty()) {
                // 读取 reasoning_effort
                Object effortObj = request.getExtraArgs().get(ReasoningConstants.OpenAI.REASONING_EFFORT);
                if (effortObj instanceof String) {
                    String effort = (String) effortObj;
                    if (ReasoningConstants.OpenAI.isValidEffort(effort)) {
                        reasoningEffort = effort;
                    } else {
                        log.warn("无效的 reasoning_effort 值: {}, 使用默认值: {}", effort, reasoningEffort);
                    }
                }
            }
            builder.reasoningEffort(reasoningEffort);
        }

        // 额外请求体参数
        if (request.getExtraBody() != null && !request.getExtraBody().isEmpty()) {
            builder.extraBody(request.getExtraBody());
        }

        // 工具调用：通过 OpenAiChatOptions 原生 toolCallbacks 注入
        // （OpenAiChatOptions 已实现 ToolCallingChatOptions，builder 支持完整运行时参数）
        if (hasToolCalling(request)) {
            if (request.getToolCallbacks() != null && !request.getToolCallbacks().isEmpty()) {
                ToolCallback[] callbacks = request.getToolCallbacks().toArray(new ToolCallback[0]);
                builder.toolCallbacks(callbacks);
                log.debug("[OpenAI] 注册 {} 个 ToolCallback", callbacks.length);
            }
            if (request.getToolContext() != null) {
                builder.toolContext(request.getToolContext().getContext());
            }

            // internalToolExecutionEnabled：框架默认关闭（false），工具执行由 Agent/调用方手动控制，
            // 与 ChatRequest / EngineChatRequest 的 @Builder.Default(false) 保持一致。
            // 注意：Spring AI 原生语义下 null 表示"启用内部执行"，这里把 null 显式收拢为 false，
            // 使框架层默认契约稳定（调用方未显式设置时工具不会被静默执行）。
            // 若业务需要 Spring AI 自动执行工具循环（模型返回 tool_calls 后自动续跑），请显式传 true。
            Boolean internalExecution = request.getInternalToolExecutionEnabled();
            if (internalExecution == null) {
                internalExecution = false;
            }
            builder.internalToolExecutionEnabled(internalExecution);
            log.debug("[OpenAI] internalToolExecutionEnabled = {}", internalExecution);
        }

        return builder.build();
    }

    /**
     * 构建智谱AI ChatOptions
     * <p>使用 {@link ZhiPuAiChatOptions} 原生 builder 构建完整参数
     * （含 toolCallbacks / toolContext / internalToolExecutionEnabled）。
     */
    private ChatOptions buildZhiPuAiChatOptions(EngineChatRequest request) {
        ZhiPuAiChatOptions.Builder builder = ZhiPuAiChatOptions.builder();

        // 模型名称
        if (request.getModel() != null && !request.getModel().isEmpty()) {
            builder.model(request.getModel());
        }

        // 温度参数
        if (request.getTemperature() != null) {
            builder.temperature(request.getTemperature().doubleValue());
        }

        // 最大Token数
        if (request.getMaxTokens() != null && request.getMaxTokens() != 0) {
            builder.maxTokens(request.getMaxTokens());
        }

        // Top P
        if (request.getTopP() != null) {
            builder.topP(request.getTopP().doubleValue());
        }

        // 停止序列
        if (request.getStop() != null && !request.getStop().isEmpty()) {
            builder.stop(request.getStop());
        }

        // 用户ID
        if (request.getUser() != null) {
            builder.user(request.getUser());
        }

        // 思考（智谱AI GLM 系列推理模型）
        builder.thinking(Boolean.TRUE.equals(request.getThinking())
                ? ZhiPuAiApi.ChatCompletionRequest.Thinking.enabled()
                : ZhiPuAiApi.ChatCompletionRequest.Thinking.disabled());

        // 额外参数
        if (request.getExtraBody() != null && !request.getExtraBody().isEmpty()) {
            if (request.getExtraBody().containsKey("requestId")) {
                builder.requestId((String) request.getExtraBody().get("requestId"));
            }
            if (request.getExtraBody().containsKey("doSample")) {
                Object doSample = request.getExtraBody().get("doSample");
                if (doSample instanceof Boolean b) {
                    builder.doSample(b);
                }
            }
        }
        if (hasToolCalling(request)) {
            if (request.getToolCallbacks() != null && !request.getToolCallbacks().isEmpty()) {
                ToolCallback[] callbacks = request.getToolCallbacks().toArray(new ToolCallback[0]);
                builder.toolCallbacks(callbacks);
                log.debug("[Zhipu] 注册 {} 个 ToolCallback", callbacks.length);
            }
            if (request.getToolContext() != null) {
                builder.toolContext(request.getToolContext().getContext());
            }

            // internalToolExecutionEnabled：框架默认关闭（false），工具执行由 Agent/调用方手动控制，
            // 与 ChatRequest / EngineChatRequest 的 @Builder.Default(false) 保持一致。
            // 注意：Spring AI 原生语义下 null 表示"启用内部执行"，这里把 null 显式收拢为 false，
            // 使框架层默认契约稳定（调用方未显式设置时工具不会被静默执行）。
            // 若业务需要 Spring AI 自动执行工具循环（模型返回 tool_calls 后自动续跑），请显式传 true。
            Boolean internalExecution = request.getInternalToolExecutionEnabled();
            if (internalExecution == null) {
                internalExecution = false;
            }
            builder.internalToolExecutionEnabled(internalExecution);
            log.debug("[Zhipu] internalToolExecutionEnabled = {}", internalExecution);
        }
        ZhiPuAiChatOptions zhiPuOptions = builder.build();

        return zhiPuOptions;
    }

    /**
     * 构建Anthropic ChatOptions 示例
     */
    /*
    private ChatOptions buildAnthropicChatOptions(EngineChatRequest request) {
        AnthropicChatOptions.Builder builder = AnthropicChatOptions.builder();
        if (request.getModel() != null) builder.withModel(request.getModel());
        if (request.getTemperature() != null) builder.withTemperature(request.getTemperature().floatValue());
        if (request.getMaxTokens() != null) builder.withMaxTokens(request.getMaxTokens());
        if (request.getTopP() != null) builder.withTopP(request.getTopP().floatValue());
        return builder.build();
    }
    */
}
