package cn.lightr.ai.core.client;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.AIEngineRegistry;
import cn.lightr.ai.core.engine.EngineChatRequest;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.MiddlewareManager;
import cn.lightr.ai.core.middleware.StreamMiddlewareManager;
import cn.lightr.ai.core.provider.ProviderRegistry;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * Light AI 统一客户端
 * 这是框架的统一入口,对外提供一致的API
 * 底层通过AIEngine实现,支持多种AI引擎
 *
 * @author Lightr
 */
@Slf4j
public class LightAIClient {

    private final ProviderRegistry providerRegistry;
    private final AIEngineRegistry engineRegistry;
    private final MiddlewareManager<ChatMessage> middlewareManager;
    private final StreamMiddlewareManager streamMiddlewareManager;

    public LightAIClient(
            ProviderRegistry providerRegistry,
            AIEngineRegistry engineRegistry,
            MiddlewareManager<ChatMessage> middlewareManager,
            StreamMiddlewareManager streamMiddlewareManager) {
        this.providerRegistry = providerRegistry;
        this.engineRegistry = engineRegistry;
        this.middlewareManager = middlewareManager;
        this.streamMiddlewareManager = streamMiddlewareManager;
    }

    /**
     * 发送聊天请求
     *
     * @param request 聊天请求
     * @return 聊天响应
     */
    public Mono<ChatMessage> chat(ChatRequest request) {
        return Mono.defer(() -> {
            // 获取Provider配置
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            // 获取AI引擎
            AIEngine engine = engineRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalStateException("AIEngine not available for: " + request.getProviderId()));

            // 构建中间件上下文
            MiddlewareContext context = MiddlewareContext.builder()
                    .providerConfig(config)
                    .messages(request.getMessages())
                    .systemPrompt(request.getSystemPrompt())
                    .model(request.getModel())
                    .temperature(request.getTemperature())
                    .maxTokens(request.getMaxTokens())
                    .extraBody(request.getExtraBody())
                    .extraArgs(request.getExtraArgs())
                    .stream(false)
                    .toolCallbacks(request.getToolCallbacks())
                    .toolContext(request.getToolContext())
                    .internalToolExecutionEnabled(request.getInternalToolExecutionEnabled())
                    .metadata(request.getMetadata())
                    .build();

            // Pass conversationId to middleware context
            if (request.getConversationId() != null) {
                Map<String, Object> extraArgs = context.getExtraArgs();
                if (extraArgs == null) {
                    extraArgs = new java.util.HashMap<>();
                    context.setExtraArgs(extraArgs);
                }
                extraArgs.put("conversationId", request.getConversationId());

                // Pass dynamic context limits to middleware
                if (request.getContextMaxMessages() != null) {
                    extraArgs.put("contextMaxMessages", request.getContextMaxMessages());
                }
                if (request.getContextMaxTokens() != null) {
                    extraArgs.put("contextMaxTokens", request.getContextMaxTokens());
                }
            }

            // 执行中间件链
            return middlewareManager.execute(context, ctx -> {
                // 转换为引擎请求
                EngineChatRequest engineRequest = convertToEngineRequest(ctx);

                // 调用AI引擎
                return engine.chat(engineRequest);
            });
        });
    }

    /**
     * 流式聊天请求
     *
     * @param request 聊天请求
     * @return 流式响应块（包含内容、推理等完整信息）
     */
    public Flux<StreamChunk> chatStream(ChatRequest request) {
        return Flux.defer(() -> {
            // 获取Provider配置
            ProviderConfig config = providerRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + request.getProviderId()));

            // 获取AI引擎
            AIEngine engine = engineRegistry.get(request.getProviderId())
                    .orElseThrow(() -> new IllegalStateException("AIEngine not available for: " + request.getProviderId()));

            // 构建中间件上下文
            MiddlewareContext context = MiddlewareContext.builder()
                    .providerConfig(config)
                    .messages(request.getMessages())
                    .systemPrompt(request.getSystemPrompt())
                    .model(request.getModel()!=null ? request.getModel() : config.getModel())
                    .temperature(request.getTemperature())
                    .maxTokens(request.getMaxTokens())
                    .extraBody(request.getExtraBody())
                    .extraArgs(request.getExtraArgs())
                    .stream(true)
                    .thinking(request.getThinking())
                    .toolCallbacks(request.getToolCallbacks())
                    .toolContext(request.getToolContext())
                    .internalToolExecutionEnabled(request.getInternalToolExecutionEnabled())
                    .metadata(request.getMetadata())
                    .build();

            // Pass conversationId to middleware context
            if (request.getConversationId() != null) {
                Map<String, Object> extraArgs = context.getExtraArgs();
                if (extraArgs == null) {
                    extraArgs = new java.util.HashMap<>();
                    context.setExtraArgs(extraArgs);
                }
                extraArgs.put("conversationId", request.getConversationId());

                // Pass dynamic context limits to middleware
                if (request.getContextMaxMessages() != null) {
                    extraArgs.put("contextMaxMessages", request.getContextMaxMessages());
                }
                if (request.getContextMaxTokens() != null) {
                    extraArgs.put("contextMaxTokens", request.getContextMaxTokens());
                }
            }

            // 执行流式中间件链
            return streamMiddlewareManager.execute(context, ctx -> {
                // 转换为引擎请求
                EngineChatRequest engineRequest = convertToEngineRequest(ctx);
                // 调用AI引擎
                return engine.chatStream(engineRequest);
            });
        });
    }

    /**
     * 转换为引擎请求
     */
    private EngineChatRequest convertToEngineRequest(MiddlewareContext context) {
        return EngineChatRequest.builder()
                .messages(context.getMessages())
                .systemPrompt(context.getSystemPrompt())
                .model(context.getModel())
                .temperature(context.getTemperature())
                .maxTokens(context.getMaxTokens())
                .extraArgs(context.getExtraArgs())
                .extraBody(context.getExtraBody())
                .thinking(context.getThinking())
                .stream(context.getStream())
                .toolCallbacks(context.getToolCallbacks())
                .toolContext(context.getToolContext())
                .internalToolExecutionEnabled(context.getInternalToolExecutionEnabled())
                .metadata(context.getMetadata())
                .build();
    }

    /**
     * 检查Provider是否可用
     */
    public boolean isProviderAvailable(String providerId) {
        return engineRegistry.get(providerId)
                .map(AIEngine::isAvailable)
                .orElse(false);
    }

    /**
     * 获取所有可用的Provider ID
     */
    public List<String> getAvailableProviders() {
        return engineRegistry.getAllEngineIds().stream()
                .filter(this::isProviderAvailable)
                .toList();
    }
}
