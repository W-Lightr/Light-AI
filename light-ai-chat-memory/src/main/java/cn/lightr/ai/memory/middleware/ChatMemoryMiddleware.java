package cn.lightr.ai.memory.middleware;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.MiddlewarePriority;
import cn.lightr.ai.memory.model.ChatMessageRecord;
import cn.lightr.ai.memory.service.ChatMemoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Middleware for automatic chat memory management
 * Loads conversation history before request and saves new messages after response
 *
 * @author Lightr
 */
@Slf4j
public class ChatMemoryMiddleware implements Middleware<ChatMessage> {

    private static final String CONVERSATION_ID_KEY = "conversationId";
    private final ChatMemoryService memoryService;

    public ChatMemoryMiddleware(ChatMemoryService memoryService) {
        this.memoryService = memoryService;
    }

    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        String conversationId = getConversationId(context);

        if (conversationId == null || conversationId.isEmpty()) {
            log.debug("No conversationId provided, skipping chat memory");
            return next.proceed(context);
        }

        // Save original messages before prepending history
        List<cn.lightr.ai.core.message.ReqMessage> originalMessages = context.getMessages();
        log.debug("Original messages count: {}", originalMessages != null ? originalMessages.size() : 0);
        if (originalMessages != null) {
            for (int i = 0; i < originalMessages.size(); i++) {
                cn.lightr.ai.core.message.ReqMessage msg = originalMessages.get(i);
                log.debug("Original message {}: role={}, content={}",
                    i, msg.getRole(), msg.getContent().substring(0, Math.min(50, msg.getContent().length())));
            }
        }

        Map<String, Object> extraArgs = context.getExtraArgs();
        if (extraArgs == null) {
            extraArgs = new java.util.HashMap<>();
            context.setExtraArgs(extraArgs);
        }
        extraArgs.put("originalMessages", originalMessages);

        // Extract dynamic context limits from extraArgs
        Integer contextMaxMessages = (Integer) extraArgs.get("contextMaxMessages");
        Integer contextMaxTokens = (Integer) extraArgs.get("contextMaxTokens");

        log.debug("Dynamic context limits: maxMessages={}, maxTokens={}", contextMaxMessages, contextMaxTokens);

        // Load conversation history and prepend to messages
        return memoryService.getHistory(conversationId, contextMaxMessages, contextMaxTokens)
            .flatMap(history -> {
                if (!history.isEmpty()) {
                    log.debug("Loaded {} messages from history for conversation: {}",
                        history.size(), conversationId);

                    // Convert Spring AI Messages to ReqMessages and prepend to context
                    List<cn.lightr.ai.core.message.ReqMessage> allMessages = new ArrayList<>();

                    // Add history messages
                    for (Message msg : history) {
                        allMessages.add(convertToReqMessage(msg));
                    }

                    // Add current messages
                    if (originalMessages != null) {
                        allMessages.addAll(originalMessages);
                    }

                    log.debug("Total messages after adding history: {}", allMessages.size());
                    context.setMessages(allMessages);
                }

                return next.proceed(context);
            })
            .flatMap(response -> {
                // Save new messages to history
                return saveToHistory(conversationId, context, response)
                    .thenReturn(response);
            })
            .onErrorResume(error -> {
                log.error("Chat memory middleware error for conversation: {}", conversationId, error);
                // Continue with request even if memory fails
                return next.proceed(context);
            });
    }

    /**
     * Save new messages to conversation history
     */
    private Mono<Void> saveToHistory(String conversationId, MiddlewareContext context, ChatMessage response) {
        List<ChatMessageRecord> newRecords = new ArrayList<>();

        // Add messages in the correct order: user messages first, then assistant response
        List<cn.lightr.ai.core.message.ReqMessage> originalMessages =
            (List<cn.lightr.ai.core.message.ReqMessage>) context.getExtraArgs().get("originalMessages");

        log.debug("Saving to history for conversation: {}, originalMessages count: {}",
            conversationId, originalMessages != null ? originalMessages.size() : 0);

        if (originalMessages != null) {
            // Add all original messages (user, system, etc.) in order
            for (int i = 0; i < originalMessages.size(); i++) {
                cn.lightr.ai.core.message.ReqMessage reqMsg = originalMessages.get(i);
                log.debug("Processing original message {}: role={}, content={}",
                    i, reqMsg.getRole(), reqMsg.getContent().substring(0, Math.min(50, reqMsg.getContent().length())));

                if (cn.lightr.ai.core.message.MessageRole.USER.equals(reqMsg.getRole())) {
                    newRecords.add(ChatMessageRecord.builder()
                        .conversationId(conversationId)
                        .content(reqMsg.getContent())
                        .type("user")
                        .build());
                } else if (cn.lightr.ai.core.message.MessageRole.SYSTEM.equals(reqMsg.getRole())) {
                    newRecords.add(ChatMessageRecord.builder()
                        .conversationId(conversationId)
                        .content(reqMsg.getContent())
                        .type("system")
                        .build());
                }
            }
        }

        // Add assistant response after user messages
        if (response != null && response.getChoices() != null && !response.getChoices().isEmpty()) {
            ChatMessage.Choice choice = response.getChoices().get(0);
            if (choice.getMessage() != null && choice.getMessage().getContent() != null) {
                String assistantContent = choice.getMessage().getContent();
                String thinking = choice.getMessage().getReasoningContent();
                log.debug("Adding assistant response: {}", assistantContent.substring(0, Math.min(50, assistantContent.length())));
                if (thinking != null) {
                    log.debug("Adding assistant thinking: {}", thinking.substring(0, Math.min(50, thinking.length())));
                }
                newRecords.add(ChatMessageRecord.builder()
                    .conversationId(conversationId)
                    .content(assistantContent)
                    .type("assistant")
                    .thinking(thinking)
                    .build());
            }
        }

        log.debug("Total records to save: {}", newRecords.size());

        if (newRecords.isEmpty()) {
            return Mono.empty();
        }

        return memoryService.addMessageRecords(conversationId, newRecords)
            .doOnSuccess(v -> log.debug("Saved {} new records to history for conversation: {}",
                newRecords.size(), conversationId))
            .onErrorResume(error -> {
                log.error("Failed to save records to history for conversation: {}",
                    conversationId, error);
                return Mono.empty(); // Don't fail the request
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
        // Execute before retry middleware to ensure history is loaded
        return MiddlewarePriority.RETRY - 1;
    }
}
