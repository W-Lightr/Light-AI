package cn.lightr.ai.core.middleware;

import reactor.core.publisher.Mono;

/**
 * @author Lightr
 * @Description 中间件接口 用于处理请求和响应的拦截和修改
 */
public interface Middleware<T> {

    /**
     * 执行中间件逻辑
     *
     * @param context 上下文对象
     * @param next 下一个中间件
     * @return 处理后的结果
     */
    Mono<T> execute(MiddlewareContext context, MiddlewareChain<T> next);

    /**
     * 获取中间件优先级
     * 优先级数字越小，执行顺序越靠前（越外层）
     * 系统保留：1-99
     * 用户自定义：100+
     *
     * @return 优先级值，默认为用户自定义默认优先级
     */
    default int getPriority() {
        return MiddlewarePriority.USER_DEFAULT;
    }
}
