package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.*;
import cn.lightr.ai.core.util.ChatMessageUtil;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 统一日志中间件
 * 同时支持普通调用和流式调用
 *
 * @author Lightr
 */
@Slf4j
public class UnifiedLoggingMiddleware implements Middleware<ChatMessage>, StreamMiddleware {

    private final boolean logRequestDetails;
    private final boolean logResponseDetails;
    private final int maxContentLength;

    public UnifiedLoggingMiddleware() {
        this(true, true, 100);
    }

    public UnifiedLoggingMiddleware(boolean logRequestDetails, boolean logResponseDetails, int maxContentLength) {
        this.logRequestDetails = logRequestDetails;
        this.logResponseDetails = logResponseDetails;
        this.maxContentLength = maxContentLength;
    }

    /**
     * 普通调用的日志处理
     */
    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        String providerId = context.getProviderConfig().getId();
        String model = getModel(context);

        long startTime = System.currentTimeMillis();

        if (logRequestDetails) {
            String userMessage = getUserMessage(context);
            log.info("[AI请求] Provider={}, Model={}, Message={}", providerId, model, userMessage);
        }

        return next.proceed(context)
            .doOnSuccess(response -> {
                long duration = System.currentTimeMillis() - startTime;
                if (logResponseDetails) {
                    String content = ChatMessageUtil.extractContent(response);
                    String truncated = content != null && content.length() > maxContentLength ?
                        content.substring(0, maxContentLength) + "..." : content;
                    log.info("[AI响应] Provider={}, 耗时={}ms, 内容={}", providerId, duration, truncated);
                } else {
                    log.info("[AI响应] Provider={}, 耗时={}ms", providerId, duration);
                }
            })
            .doOnError(error -> {
                long duration = System.currentTimeMillis() - startTime;
                log.error("[AI失败] Provider={}, 耗时={}ms, 错误={}", providerId, duration, error.getMessage());
            });
    }

    /**
     * 流式调用的日志处理
     */
    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        String providerId = context.getProviderConfig().getId();
        String model = getModel(context);
        long startTime = System.currentTimeMillis();
        if (logRequestDetails) {
            String userMessage = getUserMessage(context);
            log.info("[流式请求] Provider={}, Model={}, Message={}", providerId, model, userMessage);
        }

        AtomicInteger chunkCount = new AtomicInteger(0);
        AtomicInteger reasoningChunkCount = new AtomicInteger(0);
        AtomicLong totalLength = new AtomicLong(0);
        StringBuilder fullContent = new StringBuilder();
        StringBuilder fullReasoning = new StringBuilder();

        return next.execute(context)
            .doOnNext(chunk -> {
                if (chunk.hasContent()) {
                    chunkCount.incrementAndGet();
                    if (chunk.isReasoningBlock()) {
                        reasoningChunkCount.incrementAndGet();
                        if (chunk.getReasoning() != null) {
                            totalLength.addAndGet(chunk.getReasoning().length());
                            fullReasoning.append(chunk.getReasoning());
                        }
                    } else {
                        if (chunk.getContent() != null) {
                            totalLength.addAndGet(chunk.getContent().length());
                            fullContent.append(chunk.getContent());
                        }
                    }
                }
            })
            .doOnComplete(() -> {
                long duration = System.currentTimeMillis() - startTime;
                if (logResponseDetails) {
                    boolean hasReasoning = !fullReasoning.isEmpty();
                    String content = fullContent.toString();
                    String truncatedContent = content.length() > maxContentLength ?
                        content.substring(0, maxContentLength) + "..." : content;

                    if (hasReasoning) {
                        String reasoning = fullReasoning.toString();
                        String truncatedReasoning = reasoning.length() > maxContentLength ?
                            reasoning.substring(0, maxContentLength) + "..." : reasoning;
                        log.info("[流式完成] Provider={}, 耗时={}ms, 分块数={} (推理={}, 内容={}), 总长度={}, 推理内容={}, 回答内容={}",
                            providerId, duration, chunkCount.get(), reasoningChunkCount.get(),
                            chunkCount.get() - reasoningChunkCount.get(), totalLength.get(),
                            truncatedReasoning, truncatedContent);
                    } else {
                        log.info("[流式完成] Provider={}, 耗时={}ms, 分块数={}, 总长度={}, 内容={}",
                            providerId, duration, chunkCount.get(), totalLength.get(), truncatedContent);
                    }
                } else {
                    log.info("[流式完成] Provider={}, 耗时={}ms", providerId, duration);
                }
            })
            .doOnError(error -> {
                long duration = System.currentTimeMillis() - startTime;
                log.error("[流式失败] Provider={}, 耗时={}ms, 错误={}",
                    providerId, duration, error.getMessage());
            });
    }

    @Override
    public int getPriority() {
        return MiddlewarePriority.UNIFIED_LOGGING;
    }

    /**
     * 获取模型名称
     */
    private String getModel(MiddlewareContext context) {
        return context.getModel() != null ?
            context.getModel() : context.getProviderConfig().getModel();
    }

    /**
     * 获取用户消息（截断）
     */
    private String getUserMessage(MiddlewareContext context) {
        if (context.getMessages() == null || context.getMessages().isEmpty()) {
            return "";
        }
        String content = context.getMessages().get(context.getMessages().size() - 1).getContent();
        if (content == null) {
            return "";
        }
        return content.length() > 50 ? content.substring(0, 50) + "..." : content;
    }
}
