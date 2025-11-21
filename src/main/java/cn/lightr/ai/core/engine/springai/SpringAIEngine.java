package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.EngineChatRequest;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.MessageRole;
import cn.lightr.ai.core.message.StreamChunk;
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
import java.util.concurrent.atomic.AtomicInteger;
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
        this.name = name;
        this.chatModel = chatModel;
        this.chatClient = ChatClient.builder(chatModel).build();
        this.chatOptionsBuilder = new ChatOptionsBuilder();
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
    public Flux<StreamChunk> chatStream(EngineChatRequest request) {
        return Flux.defer(() -> {
            try {
                // 转换消息格式
                List<Message> messages = convertToSpringAIMessages(request);

                // 构建运行时ChatOptions
                ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);

                // 创建Prompt，传入运行时options
                Prompt prompt = new Prompt(messages, runtimeOptions);

                AtomicInteger chunkIndex = new AtomicInteger(0);

                // 使用 chatResponse() 获取完整的 ChatResponse 流
                return chatClient.prompt(prompt).stream().chatResponse()
                    .flatMap(chatResponse -> {
                        // 从 ChatResponse 中提取信息
                        var result = chatResponse.getResult();
                        if (result == null || result.getOutput() == null) {
                            return Flux.empty();
                        }

                        var output = result.getOutput();
                        String content = output.getText();

                        // 检查是否有推理内容（o1/o3 模型）
                        // Spring AI 的 AssistantMessage 可能包含 metadata
                        Object metadata = output.getMetadata();
                        String reasoning = null;

                        // 尝试从 metadata 中提取推理内容
                        if (metadata instanceof java.util.Map) {
                            @SuppressWarnings("unchecked")
                            var metadataMap = (java.util.Map<String, Object>) metadata;
                            Object reasoningObj = metadataMap.get("reasoning");
                            if (reasoningObj != null) {
                                reasoning = reasoningObj.toString();
                            }
                        }

                        int index = chunkIndex.getAndIncrement();

                        // 如果有推理内容，先返回推理块
                        if (reasoning != null && !reasoning.isEmpty()) {
                            StreamChunk reasoningChunk = StreamChunk.builder()
                                .reasoning(reasoning)
                                .reasoningBlock(true)
                                .index(index)
                                .isLast(false)
                                .metadata(metadata)
                                .build();

                            index = chunkIndex.getAndIncrement();

                            // 再返回内容块
                            StreamChunk contentChunk = StreamChunk.builder()
                                .content(content != null ? content : "")
                                .reasoningBlock(false)
                                .index(index)
                                .isLast(false)
                                .metadata(metadata)
                                .build();

                            return Flux.just(reasoningChunk, contentChunk);
                        } else {
                            // 只返回内容块
                            StreamChunk chunk = StreamChunk.builder()
                                .content(content != null ? content : "")
                                .reasoningBlock(false)
                                .index(index)
                                .isLast(false)
                                .metadata(metadata)
                                .build();
                            return Flux.just(chunk);
                        }
                    })
                    .concatWith(Flux.defer(() -> {
                        // 在流结束时发送完成块
                        StreamChunk doneChunk = StreamChunk.builder()
                            .finishReason("stop")
                            .isLast(true)
                            .index(chunkIndex.get())
                            .build();
                        return Flux.just(doneChunk);
                    }));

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
        log.debug("Spring AI response: {}", response);
        return ChatMessage.builder()
            .id(UUID.randomUUID().toString())
            .role(MessageRole.ASSISTANT)
            .content(response.getResult().getOutput().getText())
            .createdAt(Instant.now())
            .build();
    }
}
