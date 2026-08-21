package cn.lightr.ai.memory.storage;

import cn.lightr.ai.memory.model.ChatMessageRecord;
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
import java.util.Arrays;
import java.util.List;

/**
 * JDBC-based chat memory storage implementation
 *
 * @author Lightr
 */
@Slf4j
public class JdbcChatMemoryStorage implements ChatMemoryStorage {

    private static final String TABLE_NAME = "ai_chat_context";
    private final JdbcTemplate jdbcTemplate;

    public JdbcChatMemoryStorage(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Mono<Void> addMessages(String conversationId, List<Message> messages) {
        // Convert to records without thinking content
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
            String sql = "INSERT INTO " + TABLE_NAME + " (conversation_id, content, type, thinking) VALUES (?, ?, ?, ?)";

            log.debug("Saving {} message records to JDBC for conversation: {}",
                records.size(), conversationId);

            for (int i = 0; i < records.size(); i++) {
                ChatMessageRecord record = records.get(i);

                log.debug("Saving message record {}/{}: type={}, content={}",
                    i + 1, records.size(),
                    record.getType(),
                    record.getContent().substring(0, Math.min(50, record.getContent().length())));

                jdbcTemplate.update(sql,
                    conversationId,
                    record.getContent(),
                    record.getType(),
                    record.getThinking()
                );
            }

            log.debug("Successfully saved {} message records to JDBC storage for conversation: {}",
                records.size(), conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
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
            String sql = "SELECT id, conversation_id, content, type, thinking FROM " + TABLE_NAME + " WHERE conversation_id = ? AND deleted = 0 ORDER BY id ASC";

            List<ChatMessageRecord> records = jdbcTemplate.query(sql,
                (rs, rowNum) -> {
                    ChatMessageRecord record = ChatMessageRecord.builder()
                        .id(rs.getLong("id"))
                        .conversationId(rs.getString("conversation_id"))
                        .content(rs.getString("content"))
                        .type(rs.getString("type"))
                        .thinking(rs.getString("thinking"))
                        .build();

                    log.debug("Retrieved message record: id={}, type={}, content={}",
                        record.getId(), record.getType(),
                        record.getContent().substring(0, Math.min(50, record.getContent().length())));

                    return record;
                },
                conversationId
            );

            log.debug("Retrieved {} message records from JDBC storage for conversation: {}",
                records.size(), conversationId);
            return records;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            String sql = "UPDATE " + TABLE_NAME + " SET deleted = 1 WHERE conversation_id = ? AND deleted = 0";
            int rows = jdbcTemplate.update(sql, conversationId);
            log.debug("Logical deleted {} messages for conversation: {}", rows, conversationId);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteMessage(String conversationId, Long messageId) {
        return Mono.fromRunnable(() -> {
            String sql = "UPDATE " + TABLE_NAME + " SET deleted = 1 WHERE id = ? AND conversation_id = ? AND deleted = 0";
            int rows = jdbcTemplate.update(sql, messageId, conversationId);
            log.debug("Logical deleted message {} for conversation: {}, affected rows: {}", messageId, conversationId, rows);
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteConversation(String conversationId) {
        return clearHistory(conversationId);
    }

    @Override
    public Mono<List<String>> getConversationIds() {
        return Mono.fromCallable(() -> {
            String sql = "SELECT DISTINCT conversation_id FROM " + TABLE_NAME + " WHERE deleted = 0";
            List<String> ids = jdbcTemplate.queryForList(sql, String.class);
            return ids != null ? ids : new ArrayList<String>();
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
