package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.constants.ReasoningConstants;
import cn.lightr.ai.core.engine.EngineChatRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;
import org.springframework.ai.zhipuai.api.ZhiPuAiApi;

/**
 * ChatOptions构建器
 * 根据不同的ChatModel类型构建对应的ChatOptions
 * 支持运行时参数覆盖
 *
 * @author Lightr
 */
@Slf4j
public class ChatOptionsBuilder {
    /**
     * 根据ChatModel类型和请求参数构建ChatOptions
     *
     * @param chatModel ChatModel实例
     * @param request   引擎请求
     * @return 对应的ChatOptions实例
     */
    public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
        if (chatModel == null) {
            return null;
        }

        // 根据ChatModel的实际类型创建对应的ChatOptions
        if (chatModel instanceof OpenAiChatModel) {
            return buildOpenAiChatOptions(request);
        } else if (chatModel instanceof ZhiPuAiChatModel) {
            return buildZhiPuAiChatOptions(request);
        }

        // 可以添加其他类型的支持
        // if (chatModel instanceof AnthropicChatModel) {
        //     return buildAnthropicChatOptions(request);
        // }

        log.warn("未知的ChatModel类型: {}, 使用OpenAI兼容模式", chatModel.getClass().getName());
        return buildOpenAiChatOptions(request);
    }

    /**
     * 构建OpenAI ChatOptions
     * 支持OpenAI及其兼容API（DeepSeek、月之暗面、智谱等）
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

        // 最大Token数
        if (request.getMaxTokens() != null && request.getMaxTokens()!=0) {
            // 1.1.0 已弃用 maxTokens
            // builder.maxTokens(request.getMaxTokens());
            // 生成补全结果时可产生的 Token 数量上限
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

        // 用户ID
        if (request.getUser() != null) {
            //表示终端用户的唯一标识符，可帮助 OpenAI 监控和检测滥用行为。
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

                // 读取 reasoning_summary（可选）
                // Object summaryObj = request.getExtraArgs().get(ReasoningConstants.OpenAI.REASONING_SUMMARY);
                // if (summaryObj instanceof String) {
                //     String summary = (String) summaryObj;
                //     if (ReasoningConstants.OpenAI.isValidSummary(summary)) {
                //         reasoningSummary = summary;
                //     } else {
                //         log.warn("无效的 reasoning_summary 值: {}", summary);
                //     }
                // }
            }

            // 设置推理努力程度
            builder.reasoningEffort(reasoningEffort);
        }

        // 额外参数
        if (request.getExtraBody() != null && !request.getExtraBody().isEmpty()) {
            builder.extraBody(request.getExtraBody());
        }
        return builder.build();
    }

    /**
     * 构建智谱AI ChatOptions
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
        //思考
        if (request.getThinking() != null) {
            builder.thinking(request.getThinking()? ZhiPuAiApi.ChatCompletionRequest.Thinking.enabled(): ZhiPuAiApi.ChatCompletionRequest.Thinking.disabled());
        }
        builder.thinking(Boolean.TRUE.equals(request.getThinking()) ? ZhiPuAiApi.ChatCompletionRequest.Thinking.enabled(): ZhiPuAiApi.ChatCompletionRequest.Thinking.disabled());

        // 额外参数
        if (request.getExtraBody() != null && !request.getExtraBody().isEmpty()) {
            // 智谱AI特有参数
            if (request.getExtraBody().containsKey("requestId")) {
                builder.requestId((String) request.getExtraBody().get("requestId"));
            }
            if (request.getExtraBody().containsKey("doSample")) {
                Object doSample = request.getExtraBody().get("doSample");
                if (doSample instanceof Boolean) {
                    builder.doSample((Boolean) doSample);
                }
            }
        }

        return builder.build();
    }

    /**
     * 构建Anthropic ChatOptions
     * 示例：如果项目中使用了Claude
     */
    /*
    private ChatOptions buildAnthropicChatOptions(EngineChatRequest request) {
        AnthropicChatOptions.Builder builder = AnthropicChatOptions.builder();

        if (request.getModel() != null) {
            builder.withModel(request.getModel());
        }

        if (request.getTemperature() != null) {
            builder.withTemperature(request.getTemperature().floatValue());
        }

        if (request.getMaxTokens() != null) {
            builder.withMaxTokens(request.getMaxTokens());
        }

        if (request.getTopP() != null) {
            builder.withTopP(request.getTopP().floatValue());
        }

        return builder.build();
    }
    */
}
