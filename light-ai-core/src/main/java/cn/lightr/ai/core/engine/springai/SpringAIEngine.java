package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.constants.StringConstants;
import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.EngineChatRequest;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.message.TokenUsage;
import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.resolution.StaticToolCallbackResolver;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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

    /**
     * 工具执行最大循环次数，防止模型反复请求工具导致死循环
     */
    private static final int MAX_TOOL_ITERATIONS = 10;

    private final String name;
    private final ChatModel chatModel;
    private final ChatOptionsBuilder chatOptionsBuilder;
    private volatile boolean initialized = false;

    public SpringAIEngine(String name, ChatModel chatModel) {
        this.name = name;
        this.chatModel = chatModel;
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

    /**
     * 构建独立工具管理器。
     *
     * <p>Spring AI 2.0 中 {@link ChatModel} 不再负责工具执行，
     * 需通过独立的 {@link DefaultToolCallingManager} 手动执行工具循环。
     * 工具列表来自请求中的 ToolCallbacks（已被 ChatOptionsBuilder 写入 runtimeOptions），
     * 解析器只做名字匹配转发，不替代选项中的工具注入。</p>
     */
    private DefaultToolCallingManager buildToolCallingManager(List<ToolCallback> toolCallbacks) {
        StaticToolCallbackResolver resolver = new StaticToolCallbackResolver(toolCallbacks);
        DefaultToolExecutionExceptionProcessor exceptionProcessor = new DefaultToolExecutionExceptionProcessor(true);
        DefaultToolCallingManager.Builder builder = DefaultToolCallingManager.builder()
                .observationRegistry(ObservationRegistry.NOOP)
                .toolCallbackResolver(resolver)
                .toolExecutionExceptionProcessor(exceptionProcessor);
        return builder.build();
    }

    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        return Mono.defer(() -> {
            try {
                // 转换消息格式
                List<Message> messages = convertToSpringAIMessages(request);

                // 构建运行时ChatOptions（已包含工具调用参数）
                ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);

                // 创建Prompt
                Prompt prompt = new Prompt(messages, runtimeOptions);

                ChatResponse response = chatModel.call(prompt);

                // 工具循环：仅当请求显式启用 internalToolExecutionEnabled 且模型返回工具调用时执行
                if (Boolean.TRUE.equals(request.getInternalToolExecutionEnabled())
                        && response.hasToolCalls()) {
                    DefaultToolCallingManager toolCallingManager = buildToolCallingManager(request.getToolCallbacks());
                    int iteration = 0;
                    while (response.hasToolCalls() && iteration < MAX_TOOL_ITERATIONS) {
                        iteration++;
                        log.debug("[SpringAI] 工具轮次 {}: 执行 {} 个工具调用", iteration, response.getResult().getOutput().getToolCalls().size());
                        ToolExecutionResult executionResult = toolCallingManager.executeToolCalls(prompt, response);
                        prompt = new Prompt(executionResult.conversationHistory(), runtimeOptions);
                        response = chatModel.call(prompt);
                    }
                    if (response.hasToolCalls()) {
                        log.warn("[SpringAI] 工具执行达到最大迭代次数 {}，返回最后一次模型响应", MAX_TOOL_ITERATIONS);
                    }
                }

                return Mono.just(convertToChatMessage(response, request));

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

                // 构建运行时ChatOptions（已包含工具调用参数）
                ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);

                // 创建Prompt
                Prompt prompt = new Prompt(messages, runtimeOptions);

                // 生成唯一 ID
                String streamId = "chatcmpl-" + UUID.randomUUID().toString().substring(0, 8);
                String modelName = request.getModel() != null ? request.getModel() : "unknown";

                AtomicInteger chunkIndex = new AtomicInteger(0);
                AtomicInteger totalTokens = new AtomicInteger(0);

                // 直接调用ChatModel的stream方法
                // 使用 concatMap 保证顺序，避免消息乱序
                return chatModel.stream(prompt)
                    .concatMap(chatResponse -> {
                        // 从 ChatResponse 中提取信息
                        var result = chatResponse.getResult();
                        if (result == null || result.getOutput() == null) {
                            return Flux.empty();
                        }

                        var output = result.getOutput();
                        String delta = output.getText();

                        // 检查是否有推理内容（o1/o3 模型）
                        Object metadata = output.getMetadata();
                        String reasoning = extractReasoning(metadata);

                        // 检查是否有工具调用
                        List<AssistantMessage.ToolCall> toolCalls = output.getToolCalls();

                        // 如果有工具调用，创建工具调用块
                        if (toolCalls != null && !toolCalls.isEmpty()) {
                            int index = chunkIndex.getAndIncrement();

                            // 转换为 StreamChunk.ToolCall 格式
                            List<StreamChunk.ToolCall> streamToolCalls = toolCalls.stream()
                                .map(tc -> StreamChunk.ToolCall.builder()
                                    .index(index)
                                    .id(tc.id())
                                    .type(tc.type() != null ? tc.type() : "function")
                                    .function(StreamChunk.Function.builder()
                                        .name(tc.name())
                                        .arguments(tc.arguments())
                                        .build())
                                    .build())
                                .collect(Collectors.toList());

                            StreamChunk chunk = StreamChunk.builder()
                                .id(streamId)
                                .object("chat.completion.chunk")
                                .model(modelName)
                                .choices(List.of(
                                    StreamChunk.Choice.builder()
                                        .index(0)
                                        .delta(StreamChunk.Delta.builder()
                                            .role("assistant")
                                            .toolCalls(streamToolCalls)
                                            .build())
                                        .build()
                                ))
                                .build();

                            return Flux.just(chunk);
                        }

                        // 如果既没有内容也没有推理，跳过
                        boolean hasContent = delta != null && !delta.isEmpty();
                        boolean hasReasoning = reasoning != null && !reasoning.isEmpty();

                        if (!hasContent && !hasReasoning) {
                            return Flux.empty();
                        }

                        int index = chunkIndex.getAndIncrement();

                        // 如果有推理内容，先返回推理块
                        if (hasReasoning) {
                            StreamChunk reasoningChunk = StreamChunk.reasoning(
                                streamId,
                                modelName,
                                reasoning,
                                index
                            );

                            // 如果也有内容，再返回内容块
                            if (hasContent) {
                                StreamChunk contentChunk = StreamChunk.content(
                                    streamId,
                                    modelName,
                                    delta,
                                    chunkIndex.getAndIncrement()
                                );
                                return Flux.just(reasoningChunk, contentChunk);
                            } else {
                                // 只有推理内容
                                return Flux.just(reasoningChunk);
                            }
                        } else {
                            // 只有内容块
                            return Flux.just(
                                StreamChunk.content(streamId, modelName, delta, index)
                            );
                        }
                    })
                    .concatWith(Flux.defer(() -> {
                        // 在流结束时发送完成块
                        // 尝试获取 token 使用情况（如果可用）
                        StreamChunk.Usage usage = null;
                        if (totalTokens.get() > 0) {
                            usage = StreamChunk.Usage.builder()
                                .totalTokens(totalTokens.get())
                                .build();
                        }

                        return Flux.just(
                            StreamChunk.done(streamId, modelName, StringConstants.FinishReason.STOP, usage)
                        );
                    }));

            } catch (Exception e) {
                log.error("Spring AI stream error", e);
                return Flux.error(e);
            }
        });
    }

    /**
     * 从 metadata 中提取推理内容
     */
    private String extractReasoning(Object metadata) {
        if (metadata instanceof java.util.Map) {
            @SuppressWarnings("unchecked")
            var metadataMap = (java.util.Map<String, Object>) metadata;
            // 优先查找 reasoning_content (下划线命名，与 API 响应一致)
            Object reasoningObj = metadataMap.get("reasoning_content");
            if (reasoningObj == null) {
                // 兼容驼峰命名
                reasoningObj = metadataMap.get("reasoningContent");
            }
            if (reasoningObj != null) {
                return reasoningObj.toString();
            }
        }
        return null;
    }

    @Override
    public boolean isAvailable() {
        return initialized && chatModel != null;
    }

    @Override
    public void initialize() {
        if (!initialized) {
            log.debug("Initializing Spring AI Engine: {}", name);
            initialized = true;
        }
    }

    @Override
    public void shutdown() {
        if (initialized) {
            log.debug("Shutting down Spring AI Engine: {}", name);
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
    private Message convertMessage(cn.lightr.ai.core.message.ReqMessage msg) {
        switch (msg.getRole()) {
            case ASSISTANT:
                // 保留工具调用（手动工具循环回填的 assistant tool-call 消息）
                if (msg.getToolCalls() != null && !msg.getToolCalls().isEmpty()) {
                    List<AssistantMessage.ToolCall> toolCalls = msg.getToolCalls().stream()
                        .map(tc -> new AssistantMessage.ToolCall(
                            tc.getId(),
                            tc.getType() != null ? tc.getType() : "function",
                            tc.getFunction() != null ? tc.getFunction().getName() : null,
                            tc.getFunction() != null ? tc.getFunction().getArguments() : null))
                        .collect(Collectors.toList());
                    return AssistantMessage.builder()
                        .content(msg.getContent())
                        .toolCalls(toolCalls)
                        .build();
                }
                return new AssistantMessage(msg.getContent());
            case SYSTEM:
                return new SystemMessage(msg.getContent());
            case USER:
            default:
                return new UserMessage(msg.getContent());
        }
    }

    /**
     * 转换Spring AI响应为 ChatMessage（OpenAI 兼容格式）
     */
    private ChatMessage convertToChatMessage(ChatResponse response, EngineChatRequest request) {
        log.debug("Spring AI response: {}", response);

        // 生成唯一ID
        // String messageId = "chatcmpl-" + UUID.randomUUID().toString().substring(0, 8);
        String messageId = response.getMetadata().getId();
        String modelName = response.getMetadata().getModel();

        // 提取内容和推理
        var result = response.getResult();
        var output = result.getOutput();
        String content = output.getText();

        // 提取推理内容（Spring AI 非流式响应暂不支持，仅流式响应支持）
        Object metadata = output.getMetadata();
        String reasoningContent = extractReasoning(metadata);

        // 提取工具调用
        List<AssistantMessage.ToolCall> springToolCalls = output.getToolCalls();
        List<cn.lightr.ai.core.tool.ToolCall> toolCalls = null;
        if (springToolCalls != null && !springToolCalls.isEmpty()) {
            toolCalls = springToolCalls.stream()
                .map(tc -> cn.lightr.ai.core.tool.ToolCall.builder()
                    .id(tc.id())
                    .type(tc.type() != null ? tc.type() : "function")
                    .function(cn.lightr.ai.core.tool.FunctionCall.builder()
                        .name(tc.name())
                        .arguments(tc.arguments())
                        .build())
                    .build())
                .collect(Collectors.toList());
            log.debug("Extracted {} tool calls from response", toolCalls.size());
        }

        // 构建使用情况
        TokenUsage tokenUsage = null;
        var responseMetadata = response.getMetadata();
        if (responseMetadata != null && responseMetadata.getUsage() != null) {
            var usageInfo = responseMetadata.getUsage();
            tokenUsage = TokenUsage.builder()
                .promptTokens(usageInfo.getPromptTokens() != null ? usageInfo.getPromptTokens().intValue() : null)
                .completionTokens(usageInfo.getCompletionTokens() != null ? usageInfo.getCompletionTokens().intValue() : null)
                .totalTokens(usageInfo.getTotalTokens() != null ? usageInfo.getTotalTokens().intValue() : null)
                .build();
        }

        // 获取完成原因
        String finishReason = result.getMetadata() != null && result.getMetadata().getFinishReason() != null
                ? result.getMetadata().getFinishReason().toLowerCase()
                : StringConstants.FinishReason.STOP;

        // 构建包含工具调用的 Message
        ChatMessage.Message message = ChatMessage.Message.builder()
                .role(StringConstants.Role.ASSISTANT)
                .content(content)
                .reasoningContent(reasoningContent)
                .toolCalls(toolCalls)
                .build();

        // 构建 Choice
        ChatMessage.Choice choice = ChatMessage.Choice.builder()
                .index(0)
                .message(message)
                .finishReason(finishReason != null ? finishReason : StringConstants.FinishReason.STOP)
                .build();

        // 构建 Usage
        ChatMessage.Usage usage = null;
        if (tokenUsage != null) {
            usage = ChatMessage.Usage.builder()
                    .promptTokens(tokenUsage.getPromptTokens())
                    .completionTokens(tokenUsage.getCompletionTokens())
                    .totalTokens(tokenUsage.getTotalTokens())
                    .build();
        }

        // 构建 ChatMessage
        return ChatMessage.builder()
                .id(messageId)
                .model(modelName)
                .choices(List.of(choice))
                .usage(usage)
                .build();
    }
}
