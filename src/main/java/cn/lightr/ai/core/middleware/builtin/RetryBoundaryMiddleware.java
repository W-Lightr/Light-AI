package cn.lightr.ai.core.middleware.builtin;

import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.MiddlewarePriority;
import cn.lightr.ai.core.middleware.StreamMiddleware;
import cn.lightr.ai.core.middleware.StreamMiddlewareChain;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 重试边界中间件
 *
 * @author lightr
 * @since 1.0.0
 */
public class RetryBoundaryMiddleware implements Middleware<ChatMessage>, StreamMiddleware {


    @Override
    public int getPriority() {
        return MiddlewarePriority.RETRY_BOUNDARY;
    }

    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        // 空操作，直接传递给下一个中间件
        return next.proceed(context);
    }

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        // 空操作，直接传递给下一个中间件
        return next.execute(context);
    }
}
