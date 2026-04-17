package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import reactor.core.publisher.Mono;

/**
 * Session Memory 服务接口
 *
 * @author Lightr
 */
public interface SessionMemoryService {

    /**
     * 初始化 Session Memory
     *
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> initialize(String sessionId, String userRequest);

    /**
     * 异步提取（后台执行，不阻塞）
     *
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     */
    void triggerExtractionAsync(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 强制提取（同步执行）
     *
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> forceExtraction(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 获取 Session Memory
     *
     * @param sessionId Session ID
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> get(String sessionId);

    /**
     * 获取压缩后的摘要（用于注入 LLM）
     *
     * @param sessionId Session ID
     * @param targetTokens 目标 Token 数
     * @return Mono<String>
     */
    Mono<String> getCompressedSummary(String sessionId, int targetTokens);

    /**
     * 清除 Session Memory
     *
     * @param sessionId Session ID
     * @return Mono<Void>
     */
    Mono<Void> clear(String sessionId);

    /**
     * 判断是否需要触发提取
     *
     * @param currentTokenCount 当前 Token 数
     * @param toolCallCount 工具调用数
     * @return boolean
     */
    boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount);

    /**
     * 更新 Section
     *
     * @param sessionId Session ID
     * @param sectionName Section 名称
     * @param content 内容
     * @return Mono<Void>
     */
    Mono<Void> updateSection(String sessionId, String sectionName, String content);

    /**
     * 获取配置属性
     *
     * @return SessionMemoryProperties
     */
    SessionMemoryProperties getProperties();
}