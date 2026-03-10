package cn.lightr.ai.memory.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;

/**
 * JDBC-based chat memory storage implementation
 * Delegates to Spring AI's ChatMemory
 *
 * @author Lightr
 */
@Slf4j
public class JdbcChatMemoryStorage implements ChatMemoryStorage {

    private final ChatMemory chatMemory;

    public JdbcChatMemoryStorage(ChatMemory chatMemory) {
        this.chatMemory = chatMemory;
    }

    @Override
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        return Mono.fromRunnable(() -> {
            chatMemory.add(conversationId, messages);
            log.debug("Added {} messages to JDBC storage for conversation: {}",
                messages.size(), conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return Mono.fromCallable(() -> {
            List<Message> messages = chatMemory.get(conversationId);
            log.debug("Retrieved {} messages from JDBC storage for conversation: {}",
                messages.size(), conversationId);
            return messages;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            chatMemory.clear(conversationId);
            log.debug("Cleared JDBC storage for conversation: {}", conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteConversation(String conversationId) {
        return clearHistory(conversationId);
    }

    @Override
    public Mono<List<String>> getConversationIds() {
        // Spring AI's ChatMemory doesn't provide this method
        // Return empty list for now
        log.warn("getConversationIds() not supported by JDBC storage");
        return Mono.just(new ArrayList<>());
    }
}
