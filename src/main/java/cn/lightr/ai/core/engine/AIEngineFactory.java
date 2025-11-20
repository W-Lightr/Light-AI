package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.engine.custom.CustomAIEngine;
import cn.lightr.ai.core.engine.springai.SpringAIEngine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.SimpleApiKey;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;

/**
 * AI引擎工厂
 * 根据配置创建对应的AI引擎实例
 *
 * @author Lightr
 */
@Slf4j
public class AIEngineFactory {

    /**
     * 创建AI引擎
     *
     * @param config Provider配置
     * @return AI引擎实例
     */
    public AIEngine createEngine(ProviderConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("ProviderConfig cannot be null");
        }
        log.info("创建AI引擎: type={}, provider={}", config.getEngineType(), config.getType());
        switch (config.getEngineType()) {
            case "spring-ai":
                return createSpringAIEngine(config);
            case "custom":
                return createCustomEngine(config);
            default:
                log.warn("未知的引擎类型: {}, 使用Spring AI", config.getEngineType());
                return createSpringAIEngine(config);
        }
    }


    /**
     * 创建Spring AI引擎
     */
    private AIEngine createSpringAIEngine(ProviderConfig config) {
        ChatModel chatModel = createSpringAIChatModel(config);
        return new SpringAIEngine(config.getId(), chatModel);
    }

    /**
     * 创建Spring AI ChatModel
     */
    private ChatModel createSpringAIChatModel(ProviderConfig config) {
        // todo 根据平台选择对应引擎 如zhipu
        String providerType = config.getType().toLowerCase();

        switch (providerType) {
            case "openai":
            case "azure-openai":
            case "deepseek":
            case "zhipu":
            case "moonshot":
                return createOpenAiCompatibleModel(config);

            // 可以添加其他Spring AI支持的模型
            // case "anthropic":
            //     return createAnthropicModel(config);

            default:
                log.warn("未知的Provider类型: {}, 使用OpenAI兼容模式", providerType);
                return createOpenAiCompatibleModel(config);
        }
    }

    /**
     * 创建OpenAI兼容的模型
     */
    private ChatModel createOpenAiCompatibleModel(ProviderConfig config) {
        // 创建OpenAiApi实例，配置API Key和Base URL
        OpenAiApi.Builder apiBuilder = OpenAiApi.builder();

        // 设置API Key（必需）
        if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
            apiBuilder.apiKey(new SimpleApiKey(config.getApiKey()));
        } else {
            throw new IllegalArgumentException("API Key is required for provider: " + config.getId());
        }
        // 设置Base URL（必须）
        if (config.getBaseUrl() != null && !config.getBaseUrl().isBlank()) {
            apiBuilder.baseUrl(config.getBaseUrl());
        }else {
            throw new IllegalArgumentException("Base URL is required for provider: " + config.getId());
        }
        //completionsPath
        if (config.getCompletionsPath() != null && !config.getCompletionsPath().isBlank()) {
            apiBuilder.completionsPath(config.getCompletionsPath());
        }
        // 添加自定义请求头
        apiBuilder.headers(config.getHeaders());
        OpenAiApi api = apiBuilder.build();
        // 配置Chat Options
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
                .extraBody(config.getExtra())
                .model(config.getModel());

        // 从extra配置中获取可选参数
        if (config.getExtra() != null) {
            // Temperature
            if (config.getExtra().containsKey("temperature")) {
                Object temp = config.getExtra().get("temperature");
                optionsBuilder.temperature(temp instanceof Number ? ((Number) temp).doubleValue() : 0.7);
            } else {
                optionsBuilder.temperature(0.7);
            }

            // MaxTokens
            if (config.getExtra().containsKey("maxTokens")) {
                Object maxTokens = config.getExtra().get("maxTokens");
                optionsBuilder.maxTokens(maxTokens instanceof Number ? ((Number) maxTokens).intValue() : 2000);
            }

            // 其他可选参数
            if (config.getExtra().containsKey("topP")) {
                Object topP = config.getExtra().get("topP");
                optionsBuilder.topP(topP instanceof Number ? ((Number) topP).doubleValue() : null);
            }

            if (config.getExtra().containsKey("frequencyPenalty")) {
                Object penalty = config.getExtra().get("frequencyPenalty");
                optionsBuilder.frequencyPenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
            }

            if (config.getExtra().containsKey("presencePenalty")) {
                Object penalty = config.getExtra().get("presencePenalty");
                optionsBuilder.presencePenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
            }
        } else {
            // 默认值
            optionsBuilder.temperature(0.7);
            // optionsBuilder.maxTokens(2000);
        }

        OpenAiChatOptions options = optionsBuilder.build();

        // 使用Builder模式创建OpenAiChatModel
        return OpenAiChatModel.builder()
            .openAiApi(api)
            .defaultOptions(options)
            .build();
    }

    /**
     * 创建自定义引擎
     */
    private AIEngine createCustomEngine(ProviderConfig config) {
        return new CustomAIEngine(
            config.getId(),
            config.getApiKey(),
            config.getBaseUrl(),
            config.getModel()
        );
    }
}
