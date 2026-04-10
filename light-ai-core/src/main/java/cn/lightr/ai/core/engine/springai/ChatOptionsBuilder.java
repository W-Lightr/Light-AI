package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.constants.ReasoningConstants;
import cn.lightr.ai.core.engine.EngineChatRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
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
     * <p>当请求包含 toolCallbacks / toolContext 时，使用 ToolCallingChatOptions 包装
     * 以支持 internalToolExecutionEnabled 选项
     *
     * @param chatModel ChatModel实例
     * @param request   引擎请求
     * @return 对应的ChatOptions实例
     */
    public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
        if (chatModel == null) {
            return null;
        }

        ChatOptions baseOptions;

        if (chatModel instanceof OpenAiChatModel) {
            baseOptions = buildOpenAiChatOptions(request);
        } else if (chatModel instanceof ZhiPuAiChatModel) {
            baseOptions = buildZhiPuAiChatOptions(request);
        } else {
            log.warn("未知的ChatModel类型: {}, 使用OpenAI兼容模式", chatModel.getClass().getName());
            baseOptions = buildOpenAiChatOptions(request);
        }

        // 如果有工具调用，使用 ToolCallingChatOptions 包装以支持 internalToolExecutionEnabled
        if (hasToolCalling(request)) {
            ToolCallingChatOptions.Builder toolOptionsBuilder = ToolCallingChatOptions.builder();

            // 设置 internalToolExecutionEnabled，默认为 false（Agent 手动控制工具执行）
            Boolean internalExecution = request.getInternalToolExecutionEnabled();
            if (internalExecution == null) {
                internalExecution = false; // 默认禁用自动执行，让 Agent 控制工具执行流程
            }
            toolOptionsBuilder.internalToolExecutionEnabled(internalExecution);

            // 直接从 request 获取工具回调，而不是从 baseOptions
            if (request.getToolCallbacks() != null && !request.getToolCallbacks().isEmpty()) {
                toolOptionsBuilder.toolCallbacks(request.getToolCallbacks().toArray(new ToolCallback[0]));
            }

            // 直接从 request 获取工具上下文
            if (request.getToolContext() != null) {
                toolOptionsBuilder.toolContext(request.getToolContext().getContext());
            }

            log.debug("[ChatOptions] internalToolExecutionEnabled = {}", internalExecution);

            return toolOptionsBuilder.build();
        }

        return baseOptions;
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
        if (hasToolCalling(request)) {
            if (request.getToolCallbacks() != null && !request.getToolCallbacks().isEmpty()) {
                ToolCallback[] callbacks = request.getToolCallbacks().toArray(new ToolCallback[0]);
                builder.toolCallbacks(callbacks);
                log.debug("[OpenAI] 注册 {} 个 ToolCallback", callbacks.length);
            }
            if (request.getToolContext() != null) {
                builder.toolContext(request.getToolContext().getContext());
            }
        }

        return builder.build();
    }

    /**
     * 构建智谱AI ChatOptions
     * <p>智谱AI暂不支持 toolCallbacks 原生注入，有工具调用时回退到
     * {@link ToolCallingChatOptions} 包装，保留所有智谱参数。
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
