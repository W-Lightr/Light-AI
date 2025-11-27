package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.StreamMiddleware;
import cn.lightr.ai.core.middleware.StreamMiddlewareChain;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.retry.TransientAiException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

/**
 * @author Lightr
 * @Description 增强的重试中间件，支持普通调用和流式调用的重试
 */
@Slf4j
public class RetryMiddleware<T> implements Middleware<T>, StreamMiddleware {

    private int maxAttempts;
    private final Duration initialBackoff;
    private final Duration maxBackoff;

    /**
     * 默认构造函数 - 推荐配置
     */
    public RetryMiddleware() {
        this(3, Duration.ofSeconds(2), Duration.ofSeconds(10));
    }

    /**
     * 自定义构造函数
     *
     * @param maxAttempts 最大重试次数
     * @param initialBackoff 初始退避时间
     * @param maxBackoff 最大退避时间
     */
    public RetryMiddleware(int maxAttempts, Duration initialBackoff,
                          Duration maxBackoff) {
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
        this.maxBackoff = maxBackoff;
    }

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        //自定义重试次数
        if (context.getProviderConfig().getMaxRetries() != null) {
            maxAttempts = context.getProviderConfig().getMaxRetries();
        }
        return next.proceed(context)
                .retryWhen(createRetrySpec("普通调用", context))
                .doOnError(error ->
                    log.error("普通调用重试失败 - Provider: {}, 错误: {}",
                        context.getProviderConfig().getId(),
                        error.getMessage()));
    }

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        //自定义重试次数
        if (context.getProviderConfig().getMaxRetries() != null) {
            maxAttempts = context.getProviderConfig().getMaxRetries();
        }
        return next.execute(context)
                .retryWhen(createRetrySpec("流式调用", context))
                .doOnError(error ->
                    log.error("流式调用重试失败 - Provider: {}, 错误: {}",
                        context.getProviderConfig().getId(),
                        error.getMessage()));
    }

    /**
     * 创建重试规范
     *
     * @param type 调用类型（用于日志）
     * @param context 上下文对象
     */
    private Retry createRetrySpec(String type, MiddlewareContext context) {
        String providerId = context.getProviderConfig().getId();

        // 构建基础重试规范
        Retry retrySpec = Retry.backoff(maxAttempts, initialBackoff)
                .maxBackoff(maxBackoff)
                .doBeforeRetry(retrySignal ->
                    log.warn("[{}] 正在重试 (第 {}/{} 次) - Provider: {}, 原因: {}",
                        type,
                        retrySignal.totalRetries() + 1,
                        maxAttempts,
                        providerId,
                        retrySignal.failure().getMessage()))
                .onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> {
                    log.error("[{}] 重试次数已用尽 ({} 次) - Provider: {}, 最后错误: {}",
                        type,
                        maxAttempts,
                        providerId,
                        retrySignal.failure().getMessage());
                    return retrySignal.failure();
                });
        return retrySpec;
    }
}

