package cn.lightr.ai.memory.service;

import cn.lightr.ai.memory.autoconfigure.LightAiChatMemoryProperties;
import cn.lightr.ai.memory.model.ChatMessageRecord;
import cn.lightr.ai.memory.storage.ChatMemoryStorage;
import cn.lightr.ai.memory.storage.InMemoryChatMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Chat memory service for managing conversation history
 *
 * @author Lightr
 */
@Slf4j
public class ChatMemoryService {

    private final ChatMemoryStorage storage;
    private final ChatMemoryStorage fallbackStorage;
    private final HistoryLimiterService limiterService;
    private final LightAiChatMemoryProperties properties;

    public ChatMemoryService(
        ChatMemoryStorage storage,
        HistoryLimiterService limiterService,
        LightAiChatMemoryProperties properties
    ) {
        this.storage = storage;
        this.limiterService = limiterService;
        this.properties = properties;
        this.fallbackStorage = new InMemoryChatMemoryStorage();
    }

    /**
     * Add messages to conversation history
     *
     * @param conversationId conversation ID
     * @param messages messages to add
     * @return completion signal
     */
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        return storage.addMessages(conversationId, messages)
            .onErrorResume(error -> handleStorageError("addMessages", conversationId, error,
                () -> fallbackStorage.addMessages(conversationId, messages)));
    }

    /**
     * Add message records to conversation history (with thinking content)
     *
     * @param conversationId conversation ID
     * @param records message records to add
     * @return completion signal
     */
    public Mono<Void> addMessageRecords(String conversationId, List<ChatMessageRecord> records) {
        return storage.addMessageRecords(conversationId, records)
            .onErrorResume(error -> handleStorageError("addMessageRecords", conversationId, error,
                () -> fallbackStorage.addMessageRecords(conversationId, records)));
    }

    /**
     * Get conversation history with limits applied
     *
     * @param conversationId conversation ID
     * @return list of messages
     */
    public Mono<List<Message>> getHistory(String conversationId) {
        return getHistory(conversationId, null, null);
    }

    /**
     * Get conversation history with dynamic limits applied
     *
     * @param conversationId conversation ID
     * @param maxMessages dynamic max messages (null to use config)
     * @param maxTokens dynamic max tokens (null to use config)
     * @return list of messages
     */
    public Mono<List<Message>> getHistory(String conversationId, Integer maxMessages, Integer maxTokens) {
        return storage.getMessages(conversationId)
            .map(messages -> limiterService.applyLimits(messages, maxMessages, maxTokens))
            .onErrorResume(error -> handleStorageError("getHistory", conversationId, error,
                () -> fallbackStorage.getMessages(conversationId)
                    .map(messages -> limiterService.applyLimits(messages, maxMessages, maxTokens))));
    }

    /**
     * Get conversation history as records (with thinking content)
     * Thinking content is NOT included in context, only for frontend display
     *
     * @param conversationId conversation ID
     * @return list of message records
     */
    public Mono<List<ChatMessageRecord>> getHistoryRecords(String conversationId) {
        return getHistoryRecords(conversationId, null, null);
    }

    /**
     * Get conversation history as records with dynamic limits (with thinking content)
     * Thinking content is NOT included in context, only for frontend display
     *
     * @param conversationId conversation ID
     * @param maxMessages dynamic max messages (null to use config)
     * @param maxTokens dynamic max tokens (null to use config)
     * @return list of message records
     */
    public Mono<List<ChatMessageRecord>> getHistoryRecords(String conversationId, Integer maxMessages, Integer maxTokens) {
        return storage.getMessageRecords(conversationId)
            .map(records -> limiterService.applyLimitsToRecords(records, maxMessages, maxTokens))
            .onErrorResume(error -> handleStorageError("getHistoryRecords", conversationId, error,
                () -> fallbackStorage.getMessageRecords(conversationId)
                    .map(records -> limiterService.applyLimitsToRecords(records, maxMessages, maxTokens))));
    }

    /**
     * Clear conversation history
     *
     * @param conversationId conversation ID
     * @return completion signal
     */
    public Mono<Void> clearHistory(String conversationId) {
        return storage.clearHistory(conversationId)
            .onErrorResume(error -> handleStorageError("clearHistory", conversationId, error,
                () -> fallbackStorage.clearHistory(conversationId)));
    }

    /**
     * Delete conversation
     *
     * @param conversationId conversation ID
     * @return completion signal
     */
    public Mono<Void> deleteConversation(String conversationId) {
        return storage.deleteConversation(conversationId)
            .onErrorResume(error -> handleStorageError("deleteConversation", conversationId, error,
                () -> fallbackStorage.deleteConversation(conversationId)));
    }

    /**
     * Delete a single message
     *
     * @param conversationId conversation ID
     * @param messageId message ID
     * @return completion signal
     */
    public Mono<Void> deleteMessage(String conversationId, Long messageId) {
        return storage.deleteMessage(conversationId, messageId)
            .onErrorResume(error -> handleStorageError("deleteMessage", conversationId, error,
                () -> fallbackStorage.deleteMessage(conversationId, messageId)));
    }

    /**
     * Get all conversation IDs
     *
     * @return list of conversation IDs
     */
    public Mono<List<String>> getConversationIds() {
        return storage.getConversationIds()
            .onErrorResume(error -> handleStorageError("getConversationIds", null, error,
                fallbackStorage::getConversationIds));
    }

    /**
     * Handle storage errors based on failure mode
     */
    private <T> Mono<T> handleStorageError(
        String operation,
        String conversationId,
        Throwable error,
        java.util.function.Supplier<Mono<T>> fallback
    ) {
        String context = conversationId != null
            ? String.format("%s for conversation: %s", operation, conversationId)
            : operation;

        switch (properties.getFailureMode()) {
            case FAIL_FAST:
                log.error("Storage operation failed (FAIL_FAST): {}", context, error);
                return Mono.error(new RuntimeException("Chat memory storage failed: " + context, error));

            case FAIL_SILENT:
                log.error("Storage operation failed (FAIL_SILENT): {}", context, error);
                return Mono.empty();

            case FALLBACK_MEMORY:
                log.warn("Storage operation failed, falling back to in-memory: {}", context, error);
                return fallback.get();

            default:
                return Mono.error(error);
        }
    }
}
