package cn.lightr.ai.memory.storage;

import cn.lightr.ai.memory.model.ChatMessageRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Arrays;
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

    private final ConcurrentMap<String, List<ChatMessageRecord>> storage = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        List<ChatMessageRecord> records = messages.stream()
            .map(msg -> ChatMessageRecord.builder()
                .conversationId(conversationId)
                .content(msg.getText())
                .type(msg.getMessageType().getValue())
                .build())
            .toList();
        return addMessageRecords(conversationId, records);
    }

    @Override
    public Mono<Void> addMessageRecords(String conversationId, List<ChatMessageRecord> records) {
        return Mono.fromRunnable(() -> {
            storage.compute(conversationId, (key, existing) -> {
                List<ChatMessageRecord> list = existing != null ? existing : new ArrayList<>();
                list.addAll(records);
                return list;
            });
            log.debug("Added {} message records to conversation: {}", records.size(), conversationId);
        });
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return getMessageRecords(conversationId)
            .map(records -> {
                List<Message> messages = new ArrayList<>();
                for (ChatMessageRecord record : records) {
                    MessageType messageType = Arrays.stream(MessageType.values())
                        .filter(t -> t.getValue().equals(record.getType()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Unknown message type: " + record.getType()));
                    Message msg = switch (messageType) {
                        case USER -> new UserMessage(record.getContent());
                        case ASSISTANT -> new AssistantMessage(record.getContent());
                        case SYSTEM -> new SystemMessage(record.getContent());
                        default -> throw new IllegalArgumentException("Unknown message type: " + record.getType());
                    };
                    messages.add(msg);
                }
                return messages;
            });
    }

    @Override
    public Mono<List<ChatMessageRecord>> getMessageRecords(String conversationId) {
        return Mono.fromCallable(() -> {
            List<ChatMessageRecord> records = storage.getOrDefault(conversationId, new ArrayList<>());
            log.debug("Retrieved {} message records from conversation: {}", records.size(), conversationId);
            return new ArrayList<>(records);
        });
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            List<ChatMessageRecord> removed = storage.remove(conversationId);
            if (removed != null) {
                log.debug("Cleared {} messages from conversation: {}", removed.size(), conversationId);
            }
        });
    }

    @Override
    public Mono<Void> deleteMessage(String conversationId, Long messageId) {
        return Mono.fromRunnable(() -> {
            List<ChatMessageRecord> records = storage.get(conversationId);
            if (records != null) {
                boolean removed = records.removeIf(record -> record.getId() != null && record.getId().equals(messageId));
                if (removed) {
                    log.debug("Deleted message {} from conversation: {}", messageId, conversationId);
                } else {
                    log.debug("Message {} not found in conversation: {}", messageId, conversationId);
                }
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
