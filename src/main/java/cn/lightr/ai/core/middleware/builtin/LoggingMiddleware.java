package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 日志中间件
 */
@Slf4j
@Component
public class LoggingMiddleware<T> implements Middleware<T> {

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        long startTime = System.currentTimeMillis();

        log.info("请求开始 - Provider: {}, Model: {}",
                context.getProviderConfig().getId(),
                context.getModel());

        return next.proceed(context)
                .doOnSuccess(result -> {
                    long duration = System.currentTimeMillis() - startTime;
                    log.info("请求完成 - 耗时: {}ms", duration);
                })
                .doOnError(error -> {
                    long duration = System.currentTimeMillis() - startTime;
                    log.error("请求失败 - 耗时: {}ms, 错误: {}", duration, error.getMessage());
                });
    }
}
