package cn.lightr.ai.core.middleware;

import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 中间件链
 */
@FunctionalInterface
public interface MiddlewareChain<T> {

    /**
     * 执行下一个中间件
     *
     * @param context 上下文
     * @return 处理结果
     */
    Mono<T> proceed(MiddlewareContext context);
}
