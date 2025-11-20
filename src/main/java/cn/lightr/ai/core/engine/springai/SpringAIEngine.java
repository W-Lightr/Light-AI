package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.EngineChatRequest;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.MessageRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Spring AI引擎适配器
 * 将Spring AI的ChatModel包装成统一的AIEngine接口
 *
 * @author Lightr
 */
@Slf4j
public class SpringAIEngine implements AIEngine {

    private final String name;
    private final ChatModel chatModel;
    private final ChatClient chatClient;
    private final ChatOptionsBuilder chatOptionsBuilder;
    private volatile boolean initialized = false;

    public SpringAIEngine(String name, ChatModel chatModel) {
        this(name, chatModel, true);
    }

    public SpringAIEngine(String name, ChatModel chatModel, boolean disableSpringAiRetry) {
        this.name = name;
        this.chatModel = chatModel;
        this.chatClient = ChatClient.builder(chatModel).build();
        this.chatOptionsBuilder = new ChatOptionsBuilder();
        this.chatOptionsBuilder.setDisableSpringAiRetry(disableSpringAiRetry);

        if (disableSpringAiRetry) {
            log.info("Spring AI Engine [{}] - Spring AI默认重试已禁用，将使用框架RetryMiddleware", name);
        }
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getType() {
        return "spring-ai";
    }

    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        return Mono.defer(() -> {
            try {
                // 转换消息格式
                List<Message> messages = convertToSpringAIMessages(request);

                // 构建运行时ChatOptions（支持不同实现：OpenAI、ZhiPu等）
                ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);

                // 创建Prompt，传入运行时options
                Prompt prompt = new Prompt(messages, runtimeOptions);

                // 调用Spring AI
                return Mono.fromCallable(() -> chatClient.prompt(prompt).call().chatResponse())
                    .map(this::convertToChatMessage);

            } catch (Exception e) {
                log.error("Spring AI chat error", e);
                return Mono.error(e);
            }
        });
    }

    @Override
    public Flux<String> chatStream(EngineChatRequest request) {
        return Flux.defer(() -> {
            try {
                // 转换消息格式
                List<Message> messages = convertToSpringAIMessages(request);

                // 构建运行时ChatOptions
                ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);

                // 创建Prompt，传入运行时options
                Prompt prompt = new Prompt(messages, runtimeOptions);

                // 流式调用
                return chatClient.prompt(prompt).stream().content();

            } catch (Exception e) {
                log.error("Spring AI stream error", e);
                return Flux.error(e);
            }
        });
    }

    @Override
    public boolean isAvailable() {
        return initialized && chatModel != null;
    }

    @Override
    public void initialize() {
        if (!initialized) {
            log.info("Initializing Spring AI Engine: {}", name);
            initialized = true;
        }
    }

    @Override
    public void shutdown() {
        if (initialized) {
            log.info("Shutting down Spring AI Engine: {}", name);
            initialized = false;
        }
    }

    /**
     * 转换为Spring AI消息格式
     */
    private List<Message> convertToSpringAIMessages(EngineChatRequest request) {
        List<Message> messages = request.getMessages().stream()
            .map(this::convertMessage)
            .collect(Collectors.toList());

        // 添加系统提示词
        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isEmpty()) {
            messages.add(0, new SystemMessage(request.getSystemPrompt()));
        }

        return messages;
    }

    /**
     * 转换单个消息
     */
    private Message convertMessage(ChatMessage msg) {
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
    }

    /**
     * 转换Spring AI响应为ChatMessage
     */
    private ChatMessage convertToChatMessage(ChatResponse response) {
        return ChatMessage.builder()
            .id(UUID.randomUUID().toString())
            .role(MessageRole.ASSISTANT)
            .content(response.getResult().getOutput().getText())
            .createdAt(Instant.now())
            .build();
    }
}
