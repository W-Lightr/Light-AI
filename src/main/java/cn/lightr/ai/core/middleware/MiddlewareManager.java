package cn.lightr.ai.core.middleware;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * @author Lightr
 * @Description 中间件管理器 管理中间件的注册和执行
 */
@Slf4j
@Component
public class MiddlewareManager<T> {

    /**
     * 中间件列表
     */
    private final List<Middleware<T>> middlewares = new ArrayList<>();

    /**
     * 添加中间件
     */
    public void use(Middleware<T> middleware) {
        middlewares.add(middleware);
        log.debug("添加中间件: {}",


                middleware.getClass().getSimpleName());
    }

    /**
     * 执行中间件链
     */
    public Mono<T> execute(MiddlewareContext context, Function<MiddlewareContext, Mono<T>> finalHandler) {
        return buildChain(0, context, finalHandler);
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
        log.info("清空所有中间件");
    }

    /**
     * 获取中间件数量
     */
    public int size() {
        return middlewares.size();
    }
}
