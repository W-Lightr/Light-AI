package cn.lightr.ai.memory.storage;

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
        return Mono.fromRunnable(() -> {
            try {
                File file = getConversationFile(conversationId);
                List<MessageDTO> existing = new ArrayList<>();

                if (file.exists()) {
                    ConversationData data = objectMapper.readValue(file, ConversationData.class);
                    existing = data.getMessages();
                }

                // Convert Message to MessageDTO
                List<MessageDTO> newMessages = messages.stream()
                    .map(MessageDTO::fromMessage)
                    .collect(Collectors.toList());
                existing.addAll(newMessages);

                ConversationData data = new ConversationData(conversationId, existing);
                objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, data);

                log.debug("Saved {} messages to file for conversation: {}", messages.size(), conversationId);
            } catch (IOException e) {
                log.error("Failed to save messages for conversation: {}", conversationId, e);
                throw new RuntimeException("Failed to save messages", e);
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @Override
    public Mono<List<Message>> getMessages(String conversationId) {
        return Mono.fromCallable(() -> {
            File file = getConversationFile(conversationId);
            if (!file.exists()) {
                return new ArrayList<Message>();
            }

            try {
                ConversationData data = objectMapper.readValue(file, ConversationData.class);
                log.debug("Loaded {} messages from file for conversation: {}",
                    data.getMessages().size(), conversationId);

                // Convert MessageDTO to Message
                return data.getMessages().stream()
                    .map(MessageDTO::toMessage)
                    .collect(Collectors.toList());
            } catch (IOException e) {
                log.error("Failed to load messages for conversation: {}", conversationId, e);
                return new ArrayList<Message>();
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
        private String type;
        private String content;

        public MessageDTO() {
        }

        public MessageDTO(String type, String content) {
            this.type = type;
            this.content = content;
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

        public static MessageDTO fromMessage(Message message) {
            return new MessageDTO(
                message.getMessageType().getValue(),
                message.getText()
            );
        }

        public Message toMessage() {
            MessageType messageType = MessageType.fromValue(type);
            return switch (messageType) {
                case USER -> new UserMessage(content);
                case ASSISTANT -> new AssistantMessage(content);
                case SYSTEM -> new SystemMessage(content);
                default -> throw new IllegalArgumentException("Unknown message type: " + type);
            };
        }
    }
}
