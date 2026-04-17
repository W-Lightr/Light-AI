package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存存储实现
 * 使用 ConcurrentHashMap 存储 Session Memory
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
            .map(record -> record != null ? record.toMarkdown() : "");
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