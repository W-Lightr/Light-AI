package cn.lightr.ai.core.middleware;

import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 中间件接口 用于处理请求和响应的拦截和修改
 */
@FunctionalInterface
public interface Middleware<T> {

    /**
     * 执行中间件逻辑
     *
     * @param context 上下文对象
     * @param next 下一个中间件
     * @return 处理后的结果
     */
    Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next);
}
