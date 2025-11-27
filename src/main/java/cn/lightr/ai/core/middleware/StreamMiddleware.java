package cn.lightr.ai.core.middleware;

import cn.lightr.ai.core.message.StreamChunk;
import reactor.core.publisher.Flux;

import java.util.function.Function;

/**
 * 流式中间件接口
 * 用于处理流式请求和响应的拦截和修改
 *
 * @author Lightr
 */
public interface StreamMiddleware {

    /**
     * 执行流式中间件逻辑
     *
     * @param context 上下文对象
     * @param next 下一个中间件链
     * @return 处理后的流式响应块（包含内容、推理等完整信息）
     */
    Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next);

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
