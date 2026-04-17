package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import reactor.core.publisher.Mono;

/**
 * Session Memory 存储接口
 *
 * @author Lightr
 */
public interface SessionMemoryStorage {

    /**
     * 保存 Session Memory
     *
     * @param sessionId Session ID
     * @param record Session Memory 记录
     * @return Mono<Void>
     */
    Mono<Void> save(String sessionId, SessionMemoryRecord record);

    /**
     * 获取 Session Memory
     *
     * @param sessionId Session ID
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> get(String sessionId);

    /**
     * 获取 Markdown 格式
     *
     * @param sessionId Session ID
     * @return Mono<String>
     */
    Mono<String> getMarkdown(String sessionId);

    /**
     * 更新单个 Section
     *
     * @param sessionId Session ID
     * @param sectionName Section 名称
     * @param content Section 内容
     * @return Mono<Void>
     */
    Mono<Void> updateSection(String sessionId, String sectionName, String content);

    /**
     * 清除 Session Memory
     *
     * @param sessionId Session ID
     * @return Mono<Void>
     */
    Mono<Void> clear(String sessionId);

    /**
     * 检查是否存在
     *
     * @param sessionId Session ID
     * @return Mono<Boolean>
     */
    Mono<Boolean> exists(String sessionId);
}