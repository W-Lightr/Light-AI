/*
 * Copyright 2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Session Memory 服务接口
 *
 * 设计参考 Claude Code：
 * - 提取时：使用 LLM 分析对话（异步后台）
 * - 压缩时：直接使用已提取内容（不调用 LLM）
 *
 * @author Lightr
 */
public interface SessionMemoryService {

    /**
     * 初始化 Session Memory
     * 创建默认模板
     *
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> initialize(String sessionId, String userRequest);

    /**
     * 异步提取（后台执行，使用 LLM）
     *
     * 参考 Claude Code 的 extractSessionMemory：
     * - 在后台线程执行
     * - 调用 LLM 分析对话历史
     * - 不阻塞主流程
     *
     * @param sessionId Session ID
     * @param conversationHistory 对话历史
     */
    void triggerExtractionAsync(String sessionId, List<Message> conversationHistory);

    /**
     * 强制提取（同步执行，使用 LLM）
     *
     * @param sessionId Session ID
     * @param conversationHistory 对话历史
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> forceExtraction(String sessionId, List<Message> conversationHistory);

    /**
     * 获取 Session Memory
     *
     * @param sessionId Session ID
     * @return Mono<SessionMemoryRecord>
     */
    Mono<SessionMemoryRecord> get(String sessionId);

    /**
     * 获取 Markdown 内容
     *
     * @param sessionId Session ID
     * @return Mono<String> Markdown 内容
     */
    Mono<String> getMarkdown(String sessionId);

    /**
     * 获取压缩后的摘要（用于注入 LLM）
     *
     * 参考 Claude Code 的 trySessionMemoryCompaction：
     * - 直接使用已提取的内容
     * - 截断超长 Section
     * - 不调用 LLM
     *
     * @param sessionId Session ID
     * @param targetTokens 目标 Token 数
     * @return Mono<String> 压缩后的摘要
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
     * 参考 Claude Code 的 shouldExtractMemory：
     * - Token 阈值检查
     * - 工具调用阈值检查
     * - 最后一步是否有工具调用（安全提取点）
     *
     * @param currentTokenCount 当前 Token 数
     * @param toolCallCount 工具调用数
     * @param lastTurnHasToolCalls 最后一步是否有工具调用
     * @return boolean
     */
    boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount, boolean lastTurnHasToolCalls);

    /**
     * 保存 Markdown 内容
     *
     * @param sessionId Session ID
     * @param markdown Markdown 内容
     * @return Mono<Void>
     */
    Mono<Void> saveMarkdown(String sessionId, String markdown);

    /**
     * 获取配置属性
     *
     * @return SessionMemoryProperties
     */
    SessionMemoryProperties getProperties();

    /**
     * 检查 Session Memory 是否已初始化
     *
     * @param sessionId Session ID
     * @return Mono<Boolean>
     */
    Mono<Boolean> isInitialized(String sessionId);
}