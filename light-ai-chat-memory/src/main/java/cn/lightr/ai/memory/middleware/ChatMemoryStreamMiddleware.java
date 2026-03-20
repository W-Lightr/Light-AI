package cn.lightr.ai.memory.middleware;

import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.MiddlewarePriority;
import cn.lightr.ai.core.middleware.StreamMiddleware;
import cn.lightr.ai.core.middleware.StreamMiddlewareChain;
import cn.lightr.ai.memory.model.ChatMessageRecord;
import cn.lightr.ai.memory.service.ChatMemoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stream middleware for automatic chat memory management
 * Loads conversation history before stream and saves complete response after stream ends
 *
 * @author Lightr
 */
@Slf4j
public class ChatMemoryStreamMiddleware implements StreamMiddleware {

    private static final String CONVERSATION_ID_KEY = "conversationId";
    private final ChatMemoryService memoryService;

    public ChatMemoryStreamMiddleware(ChatMemoryService memoryService) {
        this.memoryService = memoryService;
    }

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        String conversationId = getConversationId(context);

        if (conversationId == null || conversationId.isEmpty()) {
            log.debug("No conversationId provided, skipping chat memory for stream");
            return next.execute(context);
        }

        // Save original messages before prepending history
        List<cn.lightr.ai.core.message.ReqMessage> originalMessages = context.getMessages();
        Map<String, Object> extraArgs = context.getExtraArgs();
        if (extraArgs == null) {
            extraArgs = new java.util.HashMap<>();
            context.setExtraArgs(extraArgs);
        }
        extraArgs.put("originalMessages", originalMessages);

        // Extract dynamic context limits from extraArgs
        Integer contextMaxMessages = (Integer) extraArgs.get("contextMaxMessages");
        Integer contextMaxTokens = (Integer) extraArgs.get("contextMaxTokens");

        log.debug("Dynamic context limits for stream: maxMessages={}, maxTokens={}", contextMaxMessages, contextMaxTokens);

        // Load conversation history and prepend to messages
        return memoryService.getHistory(conversationId, contextMaxMessages, contextMaxTokens)
            .flatMapMany(history -> {
                if (!history.isEmpty()) {
                    log.debug("Loaded {} messages from history for stream conversation: {}",
                        history.size(), conversationId);

                    // Convert and prepend history messages
                    List<cn.lightr.ai.core.message.ReqMessage> allMessages = new ArrayList<>();

                    for (Message msg : history) {
                        allMessages.add(convertToReqMessage(msg));
                    }

                    if (originalMessages != null) {
                        allMessages.addAll(originalMessages);
                    }

                    context.setMessages(allMessages);
                }

                // Collect complete response from stream
                StringBuilder completeResponse = new StringBuilder();
                StringBuilder reasoningContent = new StringBuilder();

                return next.execute(context)
                    .doOnNext(chunk -> {
                        if (chunk != null) {
                            // Collect content
                            if (chunk.getContent() != null) {
                                completeResponse.append(chunk.getContent());
                            }
                            // Collect reasoning content
                            if (chunk.getReasoning() != null) {
                                reasoningContent.append(chunk.getReasoning());
                            }
                        }
                    })
                    .doOnComplete(() -> {
                        // Save to history after stream completes
                        saveToHistory(conversationId, originalMessages, completeResponse.toString(), reasoningContent.toString())
                            .subscribe(
                                v -> log.debug("Saved stream response to history for conversation: {}",
                                    conversationId),
                                error -> log.error("Failed to save stream response to history: {}",
                                    conversationId, error)
                            );
                    });
            })
            .onErrorResume(error -> {
                log.error("Chat memory stream middleware error for conversation: {}",
                    conversationId, error);
                return next.execute(context);
            });
    }

    /**
     * Save new messages to conversation history
     */
    private Mono<Void> saveToHistory(String conversationId, List<cn.lightr.ai.core.message.ReqMessage> originalMessages, String assistantResponse, String reasoningContent) {
        List<ChatMessageRecord> newRecords = new ArrayList<>();

        // Add user messages from original request (not including history)
        if (originalMessages != null) {
            for (cn.lightr.ai.core.message.ReqMessage reqMsg : originalMessages) {
                if (cn.lightr.ai.core.message.MessageRole.USER.equals(reqMsg.getRole())) {
                    newRecords.add(ChatMessageRecord.builder()
                        .conversationId(conversationId)
                        .content(reqMsg.getContent())
                        .type("user")
                        .build());
                }
            }
        }

        // Add complete assistant response with reasoning content
        if (assistantResponse != null && !assistantResponse.isEmpty()) {
            ChatMessageRecord.ChatMessageRecordBuilder builder = ChatMessageRecord.builder()
                .conversationId(conversationId)
                .content(assistantResponse)
                .type("assistant");

            // Add reasoning content if present
            if (reasoningContent != null && !reasoningContent.isEmpty()) {
                builder.thinking(reasoningContent);
            }

            newRecords.add(builder.build());
        }

        if (newRecords.isEmpty()) {
            return Mono.empty();
        }

        return memoryService.addMessageRecords(conversationId, newRecords)
            .onErrorResume(error -> {
                log.error("Failed to save stream messages to history: {}", conversationId, error);
                return Mono.empty();
            });
    }

    /**
     * Convert Spring AI Message to ReqMessage
     */
    private cn.lightr.ai.core.message.ReqMessage convertToReqMessage(Message message) {
        cn.lightr.ai.core.message.MessageRole role = switch (message.getMessageType()) {
            case USER -> cn.lightr.ai.core.message.MessageRole.USER;
            case ASSISTANT -> cn.lightr.ai.core.message.MessageRole.ASSISTANT;
            case SYSTEM -> cn.lightr.ai.core.message.MessageRole.SYSTEM;
            default -> cn.lightr.ai.core.message.MessageRole.USER;
        };

        return cn.lightr.ai.core.message.ReqMessage.builder()
            .role(role)
            .content(message.getText())
            .build();
    }

    /**
     * Extract conversationId from context
     */
    private String getConversationId(MiddlewareContext context) {
        if (context.getExtraArgs() != null) {
            Object id = context.getExtraArgs().get(CONVERSATION_ID_KEY);
            if (id != null) {
                return id.toString();
            }
        }
        return null;
    }

    @Override
    public int getPriority() {
        return MiddlewarePriority.RETRY - 1;
    }
}
