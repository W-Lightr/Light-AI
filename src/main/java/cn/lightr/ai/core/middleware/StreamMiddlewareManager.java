package cn.lightr.ai.core.middleware;

import cn.lightr.ai.core.message.StreamChunk;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 流式中间件管理器
 * 管理流式中间件的注册和执行
 *
 * @author Lightr
 */
@Slf4j
public class StreamMiddlewareManager {

    /**
     * 流式中间件列表
     */
    private final List<StreamMiddleware> middlewares = new ArrayList<>();

    /**
     * 添加流式中间件
     */
    public void use(StreamMiddleware middleware) {
        middlewares.add(middleware);
        log.debug("addStreamingMiddleware: {}", middleware.getClass().getSimpleName());
    }

    /**
     * 执行流式中间件链
     *
     * @param context 上下文对象
     * @param finalHandler 最终处理器（实际的引擎调用）
     * @return 流式响应块
     */
    public Flux<StreamChunk> execute(MiddlewareContext context, Function<MiddlewareContext, Flux<StreamChunk>> finalHandler) {
        return buildChain(0, context, finalHandler);
    }

    /**
     * 递归构建流式中间件链
     */
    private Flux<StreamChunk> buildChain(int index, MiddlewareContext context, Function<MiddlewareContext, Flux<StreamChunk>> finalHandler) {
        if (index >= middlewares.size()) {
            // 到达链尾，执行最终处理器
            return finalHandler.apply(context);
        }

        StreamMiddleware current = middlewares.get(index);
        StreamMiddlewareChain next = ctx -> buildChain(index + 1, ctx, finalHandler);

        return current.execute(context, next);
    }

    /**
     * 清空所有流式中间件
     */
    public void clear() {
        middlewares.clear();
        log.debug("clearAllStreamingMiddleware");
    }

    /**
     * 获取流式中间件数量
     */
    public int size() {
        return middlewares.size();
    }
}
