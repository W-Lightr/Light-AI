package cn.lightr.ai.core.client;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.Conversation;
import cn.lightr.ai.core.message.MessageRole;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.MiddlewareManager;
import cn.lightr.ai.core.provider.ProviderRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * @author Lightr
 * @Description 统一的 AI 交互接口
 */
@Slf4j
@Component
public class FlexibleAIClient {

    private final ProviderRegistry providerRegistry;
    private final MiddlewareManager<ChatResponse> middlewareManager;

    public FlexibleAIClient(ProviderRegistry providerRegistry,
                            MiddlewareManager<ChatResponse> middlewareManager) {
        this.providerRegistry = providerRegistry;
        this.middlewareManager = middlewareManager;
    }

    /**
     * 发送聊天请求
     */
    public Mono<ChatMessage> chat(ChatRequest request) {
        return Mono.defer(() -> {
            // 获取 Provider 配置
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            // 获取 ChatClient
            ChatClient chatClient = providerRegistry.getChatClient(request.getProviderId())
                    .orElseThrow(() -> new IllegalStateException("ChatClient not available"));

            // 构建中间件上下文
            MiddlewareContext context = MiddlewareContext.builder()
                    .providerConfig(config)
                    .messages(request.getMessages())
                    .systemPrompt(request.getSystemPrompt())
                    .model(request.getModel())
                    .temperature(request.getTemperature())
                    .maxTokens(request.getMaxTokens())
                    .stream(false)
                    .tools(request.getTools())
                    .build();

            // 执行中间件链
            return middlewareManager.execute(context, ctx -> {
                // 转换消息格式
                List<Message> springAiMessages = convertMessages(ctx.getMessages());

                // 添加系统提示词
                if (ctx.getSystemPrompt() != null) {
                    springAiMessages.add(0, new SystemMessage(ctx.getSystemPrompt()));
                }

                // 创建 Prompt
                Prompt prompt = new Prompt(springAiMessages);

                // 调用 ChatClient
                return Mono.fromCallable(() -> chatClient.prompt(prompt).call().chatResponse());
            }).map(this::convertResponse);
        });
    }

    /**
     * 流式聊天请求
     */
    public Flux<String> chatStream(ChatRequest request) {
        return Flux.defer(() -> {
            // 获取 Provider 配置和 ChatClient
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            ChatClient chatClient = providerRegistry.getChatClient(request.getProviderId())
                    .orElseThrow(() -> new IllegalStateException("ChatClient not available"));

            // 转换消息格式
            List<Message> springAiMessages = convertMessages(request.getMessages());

            if (request.getSystemPrompt() != null) {
                springAiMessages.add(0, new SystemMessage(request.getSystemPrompt()));
            }

            Prompt prompt = new Prompt(springAiMessages);

            // 执行流式调用
            return chatClient.prompt(prompt).stream().content();
        });
    }

    /**
     * 转换消息格式: ChatMessage -> Spring AI Message
     */
    private List<Message> convertMessages(List<ChatMessage> messages) {
        return messages.stream()
                .map(msg -> {
                    switch (msg.getRole()) {
                        case USER:
                            return new UserMessage(msg.getContent());
                        case ASSISTANT:
                            return new AssistantMessage(msg.getContent());
                        case SYSTEM:
                            return new SystemMessage(msg.getContent());
                        default:
                            return new UserMessage(msg.getContent());
                    }
                })
                .collect(Collectors.toList());
    }

    /**
     * 转换响应格式: ChatResponse -> ChatMessage
     */
    private ChatMessage convertResponse(ChatResponse response) {
        return ChatMessage.builder()
                .id(UUID.randomUUID().toString())
                .role(MessageRole.ASSISTANT)
                .content(response.getResult().getOutput().getContent())
                .createdAt(java.time.Instant.now())
                .build();
    }

    /**
     * 使用对话上下文发送消息
     */
    public Mono<ChatMessage> chatWithConversation(Conversation conversation, String userMessage) {
        // 添加用户消息到对话
        ChatMessage userMsg = ChatMessage.builder()
                .id(UUID.randomUUID().toString())
                .role(MessageRole.USER)
                .content(userMessage)
                .createdAt(java.time.Instant.now())
                .build();

        conversation.addMessage(userMsg);

        // 创建请求
        ChatRequest request = ChatRequest.builder()
                .providerId(conversation.getProviderId())
                .model(conversation.getModel())
                .systemPrompt(conversation.getSystemPrompt())
                .messages(conversation.getMessages())
                .build();

        // 发送请求
        return chat(request)
                .doOnSuccess(response -> {
                    // 添加响应到对话
                    conversation.addMessage(response);
                });
    }
}
