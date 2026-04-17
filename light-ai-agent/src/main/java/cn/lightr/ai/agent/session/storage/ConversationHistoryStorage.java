package cn.lightr.ai.agent.session.storage;

import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversation History Storage
 * Automatically saves and loads conversation history across multiple requests
 *
 * @author Lightr
 */
@Slf4j
public class ConversationHistoryStorage {

    private final ConcurrentHashMap<String, List<Message>> historyStorage = new ConcurrentHashMap<>();

    /**
     * Save conversation history for a session
     *
     * @param sessionId Session ID
     * @param messages Conversation messages
     * @return Mono<Void>
     */
    public Mono<Void> save(String sessionId, List<Message> messages) {
        return Mono.fromRunnable(() -> {
            List<Message> copy = new ArrayList<>(messages);
            historyStorage.put(sessionId, copy);
            log.info("Saved conversation history for sessionId: {} ({} messages)",
                sessionId, messages.size());
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    /**
     * Get conversation history for a session
     *
     * @param sessionId Session ID
     * @return Mono<List<Message>>
     */
    public Mono<List<Message>> get(String sessionId) {
        return Mono.fromCallable(() -> {
            List<Message> history = historyStorage.get(sessionId);
            if (history != null) {
                log.info("Loaded conversation history for sessionId: {} ({} messages)",
                    sessionId, history.size());
                return (List<Message>) new ArrayList<>(history);
            }
            log.debug("No conversation history found for sessionId: {}", sessionId);
            return new ArrayList<Message>();
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Check if history exists for a session
     *
     * @param sessionId Session ID
     * @return boolean
     */
    public boolean exists(String sessionId) {
        return historyStorage.containsKey(sessionId);
    }

    /**
     * Clear conversation history for a session
     *
     * @param sessionId Session ID
     * @return Mono<Void>
     */
    public Mono<Void> clear(String sessionId) {
        return Mono.fromRunnable(() -> {
            historyStorage.remove(sessionId);
            log.info("Cleared conversation history for sessionId: {}", sessionId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    /**
     * Get storage size
     *
     * @return Number of sessions stored
     */
    public int size() {
        return historyStorage.size();
    }

    /**
     * Clear all storage
     */
    public void clearAll() {
        historyStorage.clear();
        log.info("Cleared all conversation history storage");
    }
}