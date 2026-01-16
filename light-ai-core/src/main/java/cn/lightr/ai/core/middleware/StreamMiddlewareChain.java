package cn.lightr.ai.core.middleware;

import cn.lightr.ai.core.message.StreamChunk;
import reactor.core.publisher.Flux;

/**
 * 流式中间件链接口
 * 用于连接流式中间件，形成责任链模式
 *
 * @author Lightr
 */
@FunctionalInterface
public interface StreamMiddlewareChain {

    /**
     * 执行下一个流式中间件
     *
     * @param context 上下文对象
     * @return 流式响应块
     */
    Flux<StreamChunk> execute(MiddlewareContext context);
}
