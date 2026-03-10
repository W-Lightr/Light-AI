package cn.lightr.ai.memory.storage;

import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Chat memory storage backend interface
 *
 * @author Lightr
 */
public interface ChatMemoryStorage {

    /**
     * Add messages to conversation history
     *
     * @param conversationId conversation ID
     * @param messages messages to add
     * @return completion signal
     */
    Mono<Void> addMessages(String conversationId, List<Message> messages);

    /**
     * Get conversation history
     *
     * @param conversationId conversation ID
     * @return list of messages
     */
    Mono<List<Message>> getMessages(String conversationId);

    /**
     * Clear conversation history
     *
     * @param conversationId conversation ID
     * @return completion signal
     */
    Mono<Void> clearHistory(String conversationId);

    /**
     * Delete conversation
     *
     * @param conversationId conversation ID
     * @return completion signal
     */
    Mono<Void> deleteConversation(String conversationId);

    /**
     * Get all conversation IDs
     *
     * @return list of conversation IDs
     */
    Mono<List<String>> getConversationIds();
}
