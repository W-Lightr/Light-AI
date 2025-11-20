package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.retry.TransientAiException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

/**
 * @author Lightr
 * @Description 增强的重试中间件
 * 支持智能重试：只对临时性错误（如503）进行重试，永久性错误不重试
 */
@Slf4j
public class RetryMiddleware<T> implements Middleware<T> {

    private final int maxAttempts;
    private final Duration initialBackoff;
    private final Duration maxBackoff;
    private final boolean onlyRetryTransient;

    /**
     * 默认构造函数 - 推荐配置
     */
    public RetryMiddleware() {
        this(3, Duration.ofSeconds(2), Duration.ofSeconds(10), true);
    }

    /**
     * 自定义构造函数
     *
     * @param maxAttempts 最大重试次数
     * @param initialBackoff 初始退避时间
     * @param maxBackoff 最大退避时间
     * @param onlyRetryTransient 是否只重试临时性错误
     */
    public RetryMiddleware(int maxAttempts, Duration initialBackoff,
                          Duration maxBackoff, boolean onlyRetryTransient) {
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
        this.maxBackoff = maxBackoff;
        this.onlyRetryTransient = onlyRetryTransient;
    }

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        return next.proceed(context)
                .retryWhen(createRetrySpec())
                .doOnError(error ->
                    log.error("重试失败 - Provider: {}, 错误: {}",
                        context.getProviderConfig().getId(),
                        error.getMessage()));
    }

    /**
     * 创建重试规范
     */
    private Retry createRetrySpec() {
        Retry retrySpec = Retry.backoff(maxAttempts, initialBackoff)
                .maxBackoff(maxBackoff)
                .doBeforeRetry(retrySignal ->
                    log.warn("正在重试 (第 {}/{} 次) - 原因: {}",
                        retrySignal.totalRetries() + 1,
                        maxAttempts,
                        retrySignal.failure().getMessage()))
                .onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> {
                    log.error("重试次数已用尽 ({} 次), 最后错误: {}",
                        maxAttempts,
                        retrySignal.failure().getMessage());
                    return retrySignal.failure();
                });

        // 如果设置为只重试临时性错误
        if (onlyRetryTransient) {
            retrySpec = retrySpec.filter(throwable -> {
                boolean isTransient = throwable instanceof TransientAiException;
                if (!isTransient) {
                    log.debug("非临时性错误，不重试: {}", throwable.getClass().getSimpleName());
                }
                return isTransient;
            });
        }

        return retrySpec;
    }
}

