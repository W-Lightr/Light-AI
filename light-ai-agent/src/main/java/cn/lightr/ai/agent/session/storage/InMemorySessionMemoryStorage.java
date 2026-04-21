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

import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存存储实现
 * 使用 ConcurrentHashMap 存储 Session Memory
 *
 * 参考 Claude Code 的存储设计：
 * - 存储完整的 Markdown 内容（LLM 输出）
 * - 快速获取用于压缩
 *
 * @author Lightr
 */
@Slf4j
public class InMemorySessionMemoryStorage implements SessionMemoryStorage {

    private final ConcurrentHashMap<String, SessionMemoryRecord> storage = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> save(String sessionId, SessionMemoryRecord record) {
        return Mono.fromRunnable(() -> {
            storage.put(sessionId, record);
            log.debug("Saved session memory for sessionId: {}, tokens: {}",
                sessionId, record.getEstimatedTokens());
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<SessionMemoryRecord> get(String sessionId) {
        return Mono.fromCallable(() -> {
            SessionMemoryRecord record = storage.get(sessionId);
            log.debug("Retrieved session memory for sessionId: {}, exists: {}",
                sessionId, record != null);
            return record;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<String> getMarkdown(String sessionId) {
        return get(sessionId)
            .map(record -> {
                if (record == null) {
                    return "";
                }
                // 优先返回原始 Markdown（LLM 输出）
                if (record.getRawMarkdown() != null && !record.getRawMarkdown().isEmpty()) {
                    return record.getRawMarkdown();
                }
                // 否则从 Sections 构建
                return record.toMarkdown();
            });
    }

    @Override
    public Mono<Void> saveMarkdown(String sessionId, String markdown) {
        return Mono.fromCallable(() -> {
            // 直接存储 Markdown 内容
            SessionMemoryRecord record = SessionMemoryRecord.builder()
                .sessionId(sessionId)
                .rawMarkdown(markdown)
                .createdAt(java.time.LocalDateTime.now())
                .updatedAt(java.time.LocalDateTime.now())
                .sections(new java.util.HashMap<>())
                .build();

            // 简单估算 Token
            int estimatedTokens = markdown.length() / 4;
            record.setEstimatedTokens(estimatedTokens);

            storage.put(sessionId, record);
            log.debug("Saved session memory markdown for sessionId: {}, length: {}",
                sessionId, markdown.length());
            return record;
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> updateSection(String sessionId, String sectionName, String content) {
        return Mono.fromRunnable(() -> {
            SessionMemoryRecord record = storage.get(sessionId);
            if (record != null) {
                record.updateSection(sectionName, content);
                log.debug("Updated section '{}' for sessionId: {}", sectionName, sessionId);
            } else {
                log.warn("Session not found for sessionId: {}", sessionId);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> clear(String sessionId) {
        return Mono.fromRunnable(() -> {
            storage.remove(sessionId);
            log.debug("Cleared session memory for sessionId: {}", sessionId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Boolean> exists(String sessionId) {
        return Mono.fromCallable(() -> storage.containsKey(sessionId))
            .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取所有 Session ID
     */
    public Mono<java.util.List<String>> getAllSessionIds() {
        return Mono.fromCallable(() -> (java.util.List<String>) new java.util.ArrayList<>(storage.keySet()))
            .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取存储大小
     */
    public int size() {
        return storage.size();
    }

    /**
     * 清空所有存储
     */
    public void clearAll() {
        storage.clear();
        log.info("Cleared all session memory storage");
    }
}