package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * AI引擎抽象接口
 * 所有AI引擎(Spring AI, 自定义引擎等)都需要实现此接口
 *
 * @author Lightr
 */
public interface AIEngine {

    /**
     * 获取引擎名称
     */
    String getName();

    /**
     * 获取引擎类型 (spring-ai, custom, openai-sdk, etc.)
     */
    String getType();

    /**
     * 同步聊天
     *
     * @param request 聊天请求
     * @return 聊天响应
     */
    Mono<ChatMessage> chat(EngineChatRequest request);

    /**
     * 流式聊天
     *
     * @param request 聊天请求
     * @return 流式响应块（包含内容、推理等完整信息）
     */
    Flux<StreamChunk> chatStream(EngineChatRequest request);

    /**
     * 检查引擎是否可用
     */
    boolean isAvailable();

    /**
     * 初始化引擎
     */
    void initialize();

    /**
     * 关闭引擎
     */
    void shutdown();
}
