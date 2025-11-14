package cn.lightr.ai.core.provider;

import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Provider 工厂
 * 负责根据配置创建对应的 ChatClient 实例
 */
@Slf4j
@Component
public class ProviderFactory {

    /**
     * Provider 类型到 Spring AI Provider ID 的静态映射
     */
    private static final Map<String, String> STATIC_PROVIDER_MAPPING = Map.ofEntries(
            Map.entry("openai", "openai"),
            Map.entry("azure-openai", "azure"),
            Map.entry("anthropic", "anthropic"),
            Map.entry("gemini", "google"),
            Map.entry("google", "google"),
            Map.entry("bedrock", "bedrock"),
            Map.entry("vertex", "vertex"),
            Map.entry("cohere", "cohere"),
            Map.entry("mistral", "mistral"),
            Map.entry("ollama", "ollama"),
            Map.entry("huggingface", "huggingface"),
            Map.entry("grok", "xai"),
            Map.entry("xai", "xai"),
            Map.entry("openai-response", "openai"),
            Map.entry("deepseek", "openai"),
            Map.entry("zhipu", "openai"),
            Map.entry("moonshot", "openai")
    );

    /**
     * 创建 ChatClient
     */
    public ChatClient createChatClient(ProviderConfig config) {
        String springAiProvider = resolveProviderId(config);
        ChatModel chatModel = createChatModel(springAiProvider, config);

        return ChatClient.builder(chatModel)
                .defaultSystem(getDefaultSystemPrompt(config))
                .build();
    }

    /**
     * 解析 Provider ID
     * 将 Cherry Studio 的 provider type 映射到 Spring AI 的 provider
     */
    public String resolveProviderId(ProviderConfig config) {
        String type = config.getType();

        // 首先检查静态映射
        String mapped = STATIC_PROVIDER_MAPPING.get(type);
        if (mapped != null) {
            log.debug("Provider 类型映射: {} -> {}", type, mapped);
            return mapped;
        }

        // 如果没有映射,直接使用原类型
        log.debug("使用原始 Provider 类型: {}", type);
        return type;
    }

    /**
     * 创建 ChatModel
     */
    private ChatModel createChatModel(String provider, ProviderConfig config) {
        switch (provider.toLowerCase()) {
            case "openai":
                return createOpenAiChatModel(config);

            case "anthropic":
                return createAnthropicChatModel(config);

            case "google":
                return createGoogleChatModel(config);

            case "azure":
                return createAzureChatModel(config);

            case "ollama":
                return createOllamaChatModel(config);

            default:
                // 默认使用 OpenAI 兼容模式
                log.warn("未知的 Provider 类型: {}, 使用 OpenAI 兼容模式", provider);
                return createOpenAiChatModel(config);
        }
    }

    /**
     * 创建 OpenAI ChatModel
     */
    private ChatModel createOpenAiChatModel(ProviderConfig config) {
        OpenAiApi api = new OpenAiApi(
                config.getBaseUrl(),
                config.getApiKey()
        );

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new OpenAiChatModel(api, options);
    }

    /**
     * 创建 Anthropic ChatModel
     */
    private ChatModel createAnthropicChatModel(ProviderConfig config) {
        AnthropicApi api = new AnthropicApi(config.getApiKey());

        AnthropicChatOptions options = AnthropicChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new AnthropicChatModel(api, options);
    }

    /**
     * 创建 Google (Gemini) ChatModel
     */
    private ChatModel createGoogleChatModel(ProviderConfig config) {
        // 使用 OpenAI 兼容模式 (Gemini 提供 OpenAI 兼容接口)
        return createOpenAiChatModel(config);
    }

    /**
     * 创建 Azure ChatModel
     */
    private ChatModel createAzureChatModel(ProviderConfig config) {
        // Azure OpenAI 使用特殊的 API 配置
        OpenAiApi api = new OpenAiApi(
                config.getBaseUrl(),
                config.getApiKey()
        );

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .withModel(config.getModel())
                .withTemperature(0.7)
                .withMaxTokens(2000)
                .build();

        return new OpenAiChatModel(api, options);
    }

    /**
     * 创建 Ollama ChatModel
     */
    private ChatModel createOllamaChatModel(ProviderConfig config) {
        // Ollama 使用 OpenAI 兼容模式
        return createOpenAiChatModel(config);
    }

    /**
     * 获取默认系统提示词
     */
    private String getDefaultSystemPrompt(ProviderConfig config) {
        Map<String, Object> extra =


                config.getExtra();
        if (extra != null && extra.containsKey("systemPrompt")) {
            return (String) extra.get("systemPrompt");
        }
        return "You are a helpful AI assistant.";
    }
}
