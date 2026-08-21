package cn.lightr.ai.memory.storage;

import cn.lightr.ai.memory.model.ChatMessageRecord;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.RedisTemplate;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Redis-based chat memory storage implementation
 *
 * @author Lightr
 */
@Slf4j
public class RedisChatMemoryStorage implements ChatMemoryStorage {

    private static final String KEY_PREFIX = "chat:memory:";
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisChatMemoryStorage(RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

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
            try {
                String key = getKey(conversationId);
                List<MessageDTO> existing = getMessageDTOsSync(conversationId);

                // Convert ChatMessageRecord to MessageDTO
                List<MessageDTO> newMessages = records.stream()
                    .map(MessageDTO::fromRecord)
                    .collect(Collectors.toList());
                existing.addAll(newMessages);

                String json = objectMapper.writeValueAsString(existing);
                redisTemplate.opsForValue().set(key, json);

                log.debug("Added {} message records to Redis for conversation: {}",
                    records.size(), conversationId);
            } catch (Exception e) {
                log.error("Failed to save message records to Redis for conversation: {}", conversationId, e);
                throw new RuntimeException("Failed to save message records to Redis", e);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return getMessageRecords(conversationId)
            .map(records -> records.stream()
                .map(record -> {
                    MessageType messageType = Arrays.stream(MessageType.values())
                        .filter(t -> t.getValue().equals(record.getType()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Unknown message type: " + record.getType()));
                    return switch (messageType) {
                        case USER -> new UserMessage(record.getContent());
                        case ASSISTANT -> new AssistantMessage(record.getContent());
                        case SYSTEM -> new SystemMessage(record.getContent());
                        default -> throw new IllegalArgumentException("Unknown message type: " + record.getType());
                    };
                })
                .collect(Collectors.toList()));
    }

    @Override
    public Mono<List<ChatMessageRecord>> getMessageRecords(String conversationId) {
        return Mono.fromCallable(() -> {
            List<MessageDTO> dtos = getMessageDTOsSync(conversationId);
            return dtos.stream()
                .map(MessageDTO::toRecord)
                .collect(Collectors.toList());
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private List<MessageDTO> getMessageDTOsSync(String conversationId) {
        try {
            String key = getKey(conversationId);
            String json = redisTemplate.opsForValue().get(key);

            if (json == null || json.isEmpty()) {
                return new ArrayList<>();
            }

            List<MessageDTO> messages = objectMapper.readValue(json, new TypeReference<List<MessageDTO>>() {});
            log.debug("Retrieved {} messages from Redis for conversation: {}",
                messages.size(), conversationId);
            return messages;
        } catch (Exception e) {
            log.error("Failed to load messages from Redis for conversation: {}", conversationId, e);
            return new ArrayList<>();
        }
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            String key = getKey(conversationId);
            redisTemplate.delete(key);
            log.debug("Cleared Redis storage for conversation: {}", conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteMessage(String conversationId, Long messageId) {
        return Mono.fromRunnable(() -> {
            try {
                List<MessageDTO> messages = getMessageDTOsSync(conversationId);
                boolean removed = messages.removeIf(msg -> msg.getId() != null && msg.getId().equals(messageId));
                if (removed) {
                    String key = getKey(conversationId);
                    String json = objectMapper.writeValueAsString(messages);
                    redisTemplate.opsForValue().set(key, json);
                    log.debug("Deleted message {} from conversation: {}", messageId, conversationId);
                } else {
                    log.debug("Message {} not found in conversation: {}", messageId, conversationId);
                }
            } catch (Exception e) {
                log.error("Failed to delete message {} for conversation: {}", messageId, conversationId, e);
                throw new RuntimeException("Failed to delete message", e);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteConversation(String conversationId) {
        return clearHistory(conversationId);
    }

    @Override
    public Mono<List<String>> getConversationIds() {
        return Mono.fromCallable(() -> {
            Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
            if (keys == null || keys.isEmpty()) {
                return new ArrayList<String>();
            }

            List<String> ids = new ArrayList<>();
            for (String key : keys) {
                ids.add(key.substring(KEY_PREFIX.length()));
            }
            return ids;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private String getKey(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    /**
     * DTO for Message serialization
     */
    private static class MessageDTO {
        private Long id;
        private String type;
        private String content;
        private String thinking;

        public MessageDTO() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public String getThinking() {
            return thinking;
        }

        public void setThinking(String thinking) {
            this.thinking = thinking;
        }

        public static MessageDTO fromRecord(ChatMessageRecord record) {
            MessageDTO dto = new MessageDTO();
            dto.id = record.getId();
            dto.type = record.getType();
            dto.content = record.getContent();
            dto.thinking = record.getThinking();
            return dto;
        }

        public ChatMessageRecord toRecord() {
            return ChatMessageRecord.builder()
                .id(id)
                .type(type)
                .content(content)
                .thinking(thinking)
                .build();
        }
    }
}
