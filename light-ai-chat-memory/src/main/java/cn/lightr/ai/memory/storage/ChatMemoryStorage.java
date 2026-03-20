package cn.lightr.ai.memory.storage;

import cn.lightr.ai.memory.model.ChatMessageRecord;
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
     * Add message records to conversation history (with thinking content)
     *
     * @param conversationId conversation ID
     * @param records message records to add
     * @return completion signal
     */
    Mono<Void> addMessageRecords(String conversationId, List<ChatMessageRecord> records);

    /**
     * Get conversation history
     *
     * @param conversationId conversation ID
     * @return list of messages
     */
    Mono<List<Message>> getMessages(String conversationId);

    /**
     * Get conversation history as records (with thinking content)
     *
     * @param conversationId conversation ID
     * @return list of message records
     */
    Mono<List<ChatMessageRecord>> getMessageRecords(String conversationId);

    /**
     * Clear conversation history
     *
     * @param conversationId conversation ID
     * @return completion signal
     */
    Mono<Void> clearHistory(String conversationId);

    /**
     * Delete a single message
     *
     * @param conversationId conversation ID
     * @param messageId message ID
     * @return completion signal
     */
    Mono<Void> deleteMessage(String conversationId, Long messageId);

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
