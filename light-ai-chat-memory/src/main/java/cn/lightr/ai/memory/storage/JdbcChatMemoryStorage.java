package cn.lightr.ai.memory.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JDBC-based chat memory storage implementation
 *
 * @author Lightr
 */
@Slf4j
public class JdbcChatMemoryStorage implements ChatMemoryStorage {

    private static final String TABLE_NAME = "AI_CHAT_CONTEXT";
    private final JdbcTemplate jdbcTemplate;

    public JdbcChatMemoryStorage(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        return Mono.fromRunnable(() -> {
            String sql = "INSERT INTO " + TABLE_NAME + " (id, conversation_id, content, type, timestamp) VALUES (?, ?, ?, ?, ?)";

            long baseTimestamp = System.currentTimeMillis();
            log.debug("Saving {} messages to JDBC for conversation: {}, base timestamp: {}",
                messages.size(), conversationId, baseTimestamp);

            for (int i = 0; i < messages.size(); i++) {
                Message message = messages.get(i);
                String id = UUID.randomUUID().toString();
                // Add milliseconds offset to ensure order
                java.sql.Timestamp timestamp = new java.sql.Timestamp(baseTimestamp + i);

                log.debug("Saving message {}/{}: type={}, timestamp={}, content={}",
                    i + 1, messages.size(),
                    message.getMessageType().getValue(),
                    timestamp,
                    message.getText().substring(0, Math.min(50, message.getText().length())));

                jdbcTemplate.update(sql,
                    id,
                    conversationId,
                    message.getText(),
                    message.getMessageType().getValue(),
                    timestamp
                );
            }

            log.debug("Successfully saved {} messages to JDBC storage for conversation: {}",
                messages.size(), conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return Mono.fromCallable(() -> {
            String sql = "SELECT id, content, type, timestamp FROM " + TABLE_NAME + " WHERE conversation_id = ? ORDER BY timestamp ASC";

            List<Message> messages = jdbcTemplate.query(sql,
                (rs, rowNum) -> {
                    String id = rs.getString("id");
                    String content = rs.getString("content");
                    String type = rs.getString("type");
                    java.sql.Timestamp timestamp = rs.getTimestamp("timestamp");
                    MessageType messageType = MessageType.fromValue(type);

                    log.debug("Retrieved message: id={}, type={}, timestamp={}, content={}",
                        id, type, timestamp, content.substring(0, Math.min(50, content.length())));

                    return switch (messageType) {
                        case USER -> new UserMessage(content);
                        case ASSISTANT -> new AssistantMessage(content);
                        case SYSTEM -> new SystemMessage(content);
                        default -> throw new IllegalArgumentException("Unknown message type: " + type);
                    };
                },
                conversationId
            );

            log.debug("Retrieved {} messages from JDBC storage for conversation: {}",
                messages.size(), conversationId);
            return messages;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            String sql = "DELETE FROM " + TABLE_NAME + " WHERE conversation_id = ?";
            jdbcTemplate.update(sql, conversationId);
            log.debug("Cleared JDBC storage for conversation: {}", conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteConversation(String conversationId) {
        return clearHistory(conversationId);
    }

    @Override
    public Mono<List<String>> getConversationIds() {
        return Mono.fromCallable(() -> {
            String sql = "SELECT DISTINCT conversation_id FROM " + TABLE_NAME;
            List<String> ids = jdbcTemplate.queryForList(sql, String.class);
            return ids != null ? ids : new ArrayList<String>();
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
