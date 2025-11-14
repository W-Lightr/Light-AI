package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 重试中间件
 */
@Slf4j
@Component
public class RetryMiddleware<T> implements Middleware<T> {

    private static final int MAX_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 1000;

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        return next.proceed(context)
                .retry(MAX_RETRIES)
                .doOnError(error -> log.warn("重试失败: {}", error.getMessage()));
    }
}

