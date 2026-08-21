package cn.lightr.ai.memory.storage;

import cn.lightr.ai.memory.model.ChatMessageRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * File-based chat memory storage implementation
 *
 * @author Lightr
 */
@Slf4j
public class FileChatMemoryStorage implements ChatMemoryStorage {

    private final String directory;
    private final ObjectMapper objectMapper;

    public FileChatMemoryStorage(String directory, ObjectMapper objectMapper) {
        this.directory = directory;
        this.objectMapper = objectMapper;
        initializeDirectory();
    }

    private void initializeDirectory() {
        try {
            Path path = Paths.get(directory);
            if (!Files.exists(path)) {
                Files.createDirectories(path);
                log.info("Created chat memory directory: {}", directory);
            }
        } catch (IOException e) {
            log.error("Failed to create chat memory directory: {}", directory, e);
            throw new RuntimeException("Failed to initialize file storage", e);
        }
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
                File file = getConversationFile(conversationId);
                List<MessageDTO> existing = new ArrayList<>();

                if (file.exists()) {
                    ConversationData data = objectMapper.readValue(file, ConversationData.class);
                    existing = data.getMessages();
                }

                // Convert ChatMessageRecord to MessageDTO
                List<MessageDTO> newMessages = records.stream()
                    .map(MessageDTO::fromRecord)
                    .collect(Collectors.toList());
                existing.addAll(newMessages);

                ConversationData data = new ConversationData(conversationId, existing);
                objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, data);

                log.debug("Saved {} message records to file for conversation: {}", records.size(), conversationId);
            } catch (IOException e) {
                log.error("Failed to save message records for conversation: {}", conversationId, e);
                throw new RuntimeException("Failed to save message records", e);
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
            File file = getConversationFile(conversationId);
            if (!file.exists()) {
                return new ArrayList<ChatMessageRecord>();
            }

            try {
                ConversationData data = objectMapper.readValue(file, ConversationData.class);
                log.debug("Loaded {} message records from file for conversation: {}",
                    data.getMessages().size(), conversationId);

                // Convert MessageDTO to ChatMessageRecord
                return data.getMessages().stream()
                    .map(MessageDTO::toRecord)
                    .collect(Collectors.toList());
            } catch (IOException e) {
                log.error("Failed to load message records for conversation: {}", conversationId, e);
                return new ArrayList<ChatMessageRecord>();
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Void> clearHistory(String conversationId) {
        return Mono.fromRunnable(() -> {
            File file = getConversationFile(conversationId);
            if (file.exists()) {
                if (file.delete()) {
                    log.debug("Deleted conversation file: {}", conversationId);
                } else {
                    log.warn("Failed to delete conversation file: {}", conversationId);
                }
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<Void> deleteMessage(String conversationId, Long messageId) {
        return Mono.fromRunnable(() -> {
            try {
                File file = getConversationFile(conversationId);
                if (!file.exists()) {
                    log.debug("Conversation file not found: {}", conversationId);
                    return;
                }

                ConversationData data = objectMapper.readValue(file, ConversationData.class);
                List<MessageDTO> messages = data.getMessages();

                boolean removed = messages.removeIf(msg -> msg.getId() != null && msg.getId().equals(messageId));
                if (removed) {
                    objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, data);
                    log.debug("Deleted message {} from conversation: {}", messageId, conversationId);
                } else {
                    log.debug("Message {} not found in conversation: {}", messageId, conversationId);
                }
            } catch (IOException e) {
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
            Path dirPath = Paths.get(directory);
            if (!Files.exists(dirPath)) {
                return new ArrayList<String>();
            }

            try (Stream<Path> paths = Files.list(dirPath)) {
                return paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json"))
                    .map(p -> {
                        String fileName = p.getFileName().toString();
                        return fileName.substring(0, fileName.length() - 5); // Remove .json
                    })
                    .collect(Collectors.toList());
            } catch (IOException e) {
                log.error("Failed to list conversation files", e);
                return new ArrayList<String>();
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private File getConversationFile(String conversationId) {
        return new File(directory, conversationId + ".json");
    }

    /**
     * Data class for JSON serialization
     */
    private static class ConversationData {
        private String conversationId;
        private List<MessageDTO> messages;

        public ConversationData() {
        }

        public ConversationData(String conversationId, List<MessageDTO> messages) {
            this.conversationId = conversationId;
            this.messages = messages;
        }

        public String getConversationId() {
            return conversationId;
        }

        public void setConversationId(String conversationId) {
            this.conversationId = conversationId;
        }

        public List<MessageDTO> getMessages() {
            return messages;
        }

        public void setMessages(List<MessageDTO> messages) {
            this.messages = messages;
        }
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

        public MessageDTO(Long id, String type, String content, String thinking) {
            this.id = id;
            this.type = type;
            this.content = content;
            this.thinking = thinking;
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
            return new MessageDTO(record.getId(), record.getType(), record.getContent(), record.getThinking());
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
