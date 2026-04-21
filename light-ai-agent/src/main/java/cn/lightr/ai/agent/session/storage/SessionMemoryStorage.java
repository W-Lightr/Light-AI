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
package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import reactor.core.publisher.Mono;

/**
 * Session Memory 存储接口
 *
 * 参考 Claude Code 的存储设计：
 * - 存储完整的 Markdown 内容（LLM 输出）
 * - 支持直接获取 Markdown 用于压缩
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
     * @return Mono<String> Markdown 内容
     */
    Mono<String> getMarkdown(String sessionId);

    /**
     * 直接保存 Markdown 内容
     *
     * 参考 Claude Code：LLM 输出的完整 Markdown 直接存储
     *
     * @param sessionId Session ID
     * @param markdown Markdown 内容
     * @return Mono<Void>
     */
    Mono<Void> saveMarkdown(String sessionId, String markdown);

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