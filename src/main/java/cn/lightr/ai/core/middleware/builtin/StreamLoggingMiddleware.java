package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.StreamMiddleware;
import cn.lightr.ai.core.middleware.StreamMiddlewareChain;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 流式日志中间件
 * 记录流式请求和响应的关键信息
 *
 * @author Lightr
 */
@Slf4j
public class StreamLoggingMiddleware implements StreamMiddleware {

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        String providerId = context.getProviderConfig().getId();
        String model = context.getModel() != null ? context.getModel() : context.getProviderConfig().getModel();

        // 记录请求开始
        long startTime = System.currentTimeMillis();
        String userMessage = context.getMessages().isEmpty() ? "" :
            context.getMessages().get(context.getMessages().size() - 1).getContent();
        String truncatedMessage = userMessage.length() > 50 ?
            userMessage.substring(0, 50) + "..." : userMessage;

        log.info("[流式请求] Provider={}, Model={}, Message={}",
            providerId, model, truncatedMessage);

        AtomicInteger chunkCount = new AtomicInteger(0);
        AtomicLong totalLength = new AtomicLong(0);

        return next.execute(context)
            .doOnNext(chunk -> {
                if (chunk.hasContent()) {
                    chunkCount.incrementAndGet();
                    // 获取内容或推理
                    String content = chunk.getContent();
                    String reasoning = chunk.getReasoning();
                    if (content != null) {
                        totalLength.addAndGet(content.length());
                    }
                    if (reasoning != null) {
                        totalLength.addAndGet(reasoning.length());
                    }
                }
            })
            .doOnComplete(() -> {
                long duration = System.currentTimeMillis() - startTime;
                log.info("[流式完成] Provider={}, 耗时={}ms, 分块数={}, 总长度={}",
                    providerId, duration, chunkCount.get(), totalLength.get());
            })
            .doOnError(error -> {
                long duration = System.currentTimeMillis() - startTime;
                log.error("[流式失败] Provider={}, 耗时={}ms, 错误={}",
                    providerId, duration, error.getMessage());
            });
    }
}
