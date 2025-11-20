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
 */
@Slf4j
public class RetryMiddleware<T> implements Middleware<T> {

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
        if (context.getProviderConfig().getMaxRetries()!=null ){
            maxAttempts = context.getProviderConfig().getMaxRetries();
        }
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
        // 构建基础重试规范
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
        return retrySpec;
    }
}

