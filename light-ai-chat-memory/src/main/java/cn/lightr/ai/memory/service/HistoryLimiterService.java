package cn.lightr.ai.memory.service;

import cn.lightr.ai.memory.autoconfigure.LightAiChatMemoryProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;

import java.util.ArrayList;
import java.util.List;

/**
 * Service to limit conversation history based on configured strategy
 *
 * @author Lightr
 */
@Slf4j
public class HistoryLimiterService {

    private final LightAiChatMemoryProperties properties;

    public HistoryLimiterService(LightAiChatMemoryProperties properties) {
        this.properties = properties;
    }

    /**
     * Apply history limits to message list
     *
     * @param messages original messages
     * @return limited messages
     */
    public List<Message> applyLimits(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return messages;
        }

        List<Message> limited = messages;

        // Apply strategy-based limiting
        if (properties.getStrategy() == LightAiChatMemoryProperties.RetentionStrategy.KEEP_SYSTEM_AND_RECENT) {
            limited = applyKeepSystemAndRecent(limited);
        } else {
            limited = applyKeepRecent(limited);
        }

        // Apply token limit if configured
        if (properties.getMaxTokens() > 0) {
            limited = applyTokenLimit(limited);
        }

        if (limited.size() < messages.size()) {
            log.debug("Limited history from {} to {} messages", messages.size(), limited.size());
        }

        return limited;
    }

    /**
     * Keep most recent N messages
     */
    private List<Message> applyKeepRecent(List<Message> messages) {
        int maxMessages = properties.getMaxMessages();
        if (messages.size() <= maxMessages) {
            return messages;
        }

        return new ArrayList<>(messages.subList(messages.size() - maxMessages, messages.size()));
    }

    /**
     * Keep system messages + most recent N user/assistant messages
     */
    private List<Message> applyKeepSystemAndRecent(List<Message> messages) {
        List<Message> systemMessages = new ArrayList<>();
        List<Message> otherMessages = new ArrayList<>();

        for (Message message : messages) {
            if (message.getMessageType() == MessageType.SYSTEM) {
                systemMessages.add(message);
            } else {
                otherMessages.add(message);
            }
        }

        int maxMessages = properties.getMaxMessages();
        int availableSlots = maxMessages - systemMessages.size();

        if (availableSlots <= 0) {
            log.warn("System messages exceed max messages limit, keeping only system messages");
            return systemMessages;
        }

        if (otherMessages.size() <= availableSlots) {
            List<Message> result = new ArrayList<>(systemMessages);
            result.addAll(otherMessages);
            return result;
        }

        List<Message> recentOthers = otherMessages.subList(
            otherMessages.size() - availableSlots,
            otherMessages.size()
        );

        List<Message> result = new ArrayList<>(systemMessages);
        result.addAll(recentOthers);
        return result;
    }

    /**
     * Apply token limit (simple estimation based on content length)
     */
    private List<Message> applyTokenLimit(List<Message> messages) {
        int maxTokens = properties.getMaxTokens();
        int estimatedTokens = 0;
        List<Message> result = new ArrayList<>();

        // Process messages in reverse order (keep most recent)
        for (int i = messages.size() - 1; i >= 0; i--) {
            Message message = messages.get(i);
            int messageTokens = estimateTokens(message);

            if (estimatedTokens + messageTokens > maxTokens && !result.isEmpty()) {
                break;
            }

            result.add(0, message);
            estimatedTokens += messageTokens;
        }

        return result;
    }

    /**
     * Estimate tokens for a message (rough approximation: 1 token ≈ 4 characters)
     */
    private int estimateTokens(Message message) {
        String content = message.getText();
        if (content == null) {
            return 0;
        }
        return content.length() / 4;
    }
}
