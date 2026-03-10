package cn.lightr.ai.memory.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory chat memory storage implementation
 *
 * @author Lightr
 */
@Slf4j
public class InMemoryChatMemoryStorage implements ChatMemoryStorage {

    private final ConcurrentMap<String, List<Message>> storage = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        return Mono.fromRunnable(() -> {
            storage.compute(conversationId, (key, existing) -> {
                List<Message> list = existing != null ? existing : new ArrayList<>();
                list.addAll(messages);
                return list;
            });
            log.debug("Added {} messages to conversation: {}", messages.size(), conversationId);
        });
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return Mono.fromCallable(() -> {
            List<Message> messages = storage.getOrDefault(conversationId, new ArrayList<>());
            log.debug("Retrieved {} messages from conversation: {}", messages.size(), conversationId);
            return new ArrayList<>(messages);
        });
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            List<Message> removed = storage.remove(conversationId);
            if (removed != null) {
                log.debug("Cleared {} messages from conversation: {}", removed.size(), conversationId);
            }
        });
    }

    @Override
    public Mono<Void> deleteConversation(String conversationId) {
        return clearHistory(conversationId);
    }

    @Override
    public Mono<List<String>> getConversationIds() {
        return Mono.fromCallable(() -> new ArrayList<>(storage.keySet()));
    }
}
