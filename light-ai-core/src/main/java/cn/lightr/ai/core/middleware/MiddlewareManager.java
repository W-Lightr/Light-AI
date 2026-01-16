package cn.lightr.ai.core.middleware;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * @author Lightr
 * @Description 中间件管理器 管理中间件的注册和执行
 */
@Slf4j
public class MiddlewareManager<T> {

    /**
     * 中间件列表
     */
    private final List<Middleware<T>> middlewares = new ArrayList<>();

    /**
     * 是否已排序
     */
    private boolean sorted = false;

    /**
     * 添加中间件
     */
    public void use(Middleware<T> middleware) {
        middlewares.add(middleware);
        sorted = false; // 添加新中间件后需要重新排序
        log.debug("AddMiddleware: {} (Priority: {})",
                middleware.getClass().getSimpleName(),
                middleware.getPriority());
    }

    /**
     * 执行中间件链
     */
    public Mono<T> execute(MiddlewareContext context, Function<MiddlewareContext, Mono<T>> finalHandler) {
        ensureSorted();
        return buildChain(0, context, finalHandler);
    }

    /**
     * 确保中间件按优先级排序
     */
    private void ensureSorted() {
        if (!sorted && !middlewares.isEmpty()) {
            middlewares.sort(Comparator.comparingInt(Middleware::getPriority));
            sorted = true;

            if (log.isDebugEnabled()) {
                for (int i = 0; i < middlewares.size(); i++) {
                    Middleware<T> m = middlewares.get(i);
                    log.debug("  {}. {} (Priority: {})",
                            i + 1,
                            m.getClass().getSimpleName(),
                            m.getPriority());
                }
            }
        }
    }

    /**
     * 递归构建中间件链
     */
    private Mono<T> buildChain(int index, MiddlewareContext context, Function<MiddlewareContext, Mono<T>> finalHandler) {
        if (index >= middlewares.size()) {
            // 到达链尾,执行最终处理器
            return finalHandler.apply(context);
        }

        Middleware<T> current = middlewares.get(index);
        MiddlewareChain<T> next = ctx -> buildChain(index + 1, ctx, finalHandler);

        return current.execute(context, next);
    }

    /**
     * 清空所有中间件
     */
    public void clear() {
        middlewares.clear();
        sorted = false;
        log.debug("ClearAllMiddleware");
    }

    /**
     * 获取中间件数量
     */
    public int size() {
        return middlewares.size();
    }
}
