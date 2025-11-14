package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 速率限制中间件
 */
@Slf4j
@Component
public class RateLimitMiddleware<T> implements Middleware<T> {

    @Override
    public Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next) {
        // 实现速率限制逻辑
        // 这里简化实现,实际应使用令牌桶或滑动窗口算法
        return next.proceed(context);
    }
}
