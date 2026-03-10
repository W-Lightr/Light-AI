package cn.lightr.ai.memory.storage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.data.redis.core.RedisTemplate;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
        return Mono.fromRunnable(() -> {
            try {
                String key = getKey(conversationId);
                List<Message> existing = getMessagesSync(conversationId);
                existing.addAll(messages);

                String json = objectMapper.writeValueAsString(existing);
                redisTemplate.opsForValue().set(key, json);

                log.debug("Added {} messages to Redis for conversation: {}",
                    messages.size(), conversationId);
            } catch (Exception e) {
                log.error("Failed to save messages to Redis for conversation: {}", conversationId, e);
                throw new RuntimeException("Failed to save messages to Redis", e);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return Mono.fromCallable(() -> getMessagesSync(conversationId))
            .subscribeOn(Schedulers.boundedElastic());
    }

    private List<Message> getMessagesSync(String conversationId) {
        try {
            String key = getKey(conversationId);
            String json = redisTemplate.opsForValue().get(key);

            if (json == null || json.isEmpty()) {
                return new ArrayList<>();
            }

            List<Message> messages = objectMapper.readValue(json, new TypeReference<List<Message>>() {});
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
}
