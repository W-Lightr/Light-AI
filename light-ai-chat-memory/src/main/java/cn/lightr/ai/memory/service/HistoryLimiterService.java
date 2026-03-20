package cn.lightr.ai.memory.service;

import cn.lightr.ai.memory.autoconfigure.LightAiChatMemoryProperties;
import cn.lightr.ai.memory.model.ChatMessageRecord;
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
        return applyLimits(messages, null, null);
    }

    /**
     * Apply history limits to message list with dynamic parameters
     *
     * @param messages original messages
     * @param maxMessages dynamic max messages (null to use config)
     * @param maxTokens dynamic max tokens (null to use config)
     * @return limited messages
     */
    public List<Message> applyLimits(List<Message> messages, Integer maxMessages, Integer maxTokens) {
        if (messages == null || messages.isEmpty()) {
            return messages;
        }

        // Use dynamic parameters or fall back to config
        int effectiveMaxMessages = maxMessages != null ? maxMessages : properties.getMaxMessages();
        int effectiveMaxTokens = maxTokens != null ? maxTokens : properties.getMaxTokens();

        log.debug("Applying limits: maxMessages={}, maxTokens={} (dynamic: {}, {})",
            effectiveMaxMessages, effectiveMaxTokens, maxMessages, maxTokens);

        List<Message> limited = messages;

        // Apply strategy-based limiting
        if (properties.getStrategy() == LightAiChatMemoryProperties.RetentionStrategy.KEEP_SYSTEM_AND_RECENT) {
            limited = applyKeepSystemAndRecent(limited, effectiveMaxMessages);
        } else {
            limited = applyKeepRecent(limited, effectiveMaxMessages);
        }

        // Apply token limit if configured
        if (effectiveMaxTokens > 0) {
            limited = applyTokenLimit(limited, effectiveMaxTokens);
        }

        if (limited.size() < messages.size()) {
            log.debug("Limited history from {} to {} messages", messages.size(), limited.size());
        }

        return limited;
    }

    /**
     * Keep most recent N messages
     */
    private List<Message> applyKeepRecent(List<Message> messages, int maxMessages) {
        if (messages.size() <= maxMessages) {
            return messages;
        }

        return new ArrayList<>(messages.subList(messages.size() - maxMessages, messages.size()));
    }

    /**
     * Keep system messages + most recent N user/assistant messages
     */
    private List<Message> applyKeepSystemAndRecent(List<Message> messages, int maxMessages) {
        List<Message> systemMessages = new ArrayList<>();
        List<Message> otherMessages = new ArrayList<>();

        for (Message message : messages) {
            if (message.getMessageType() == MessageType.SYSTEM) {
                systemMessages.add(message);
            } else {
                otherMessages.add(message);
            }
        }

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
    private List<Message> applyTokenLimit(List<Message> messages, int maxTokens) {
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

    // ============ ChatMessageRecord methods ============

    /**
     * Apply history limits to message record list
     *
     * @param records original records
     * @return limited records
     */
    public List<ChatMessageRecord> applyLimitsToRecords(List<ChatMessageRecord> records) {
        return applyLimitsToRecords(records, null, null);
    }

    /**
     * Apply history limits to message record list with dynamic parameters
     *
     * @param records original records
     * @param maxMessages dynamic max messages (null to use config)
     * @param maxTokens dynamic max tokens (null to use config)
     * @return limited records
     */
    public List<ChatMessageRecord> applyLimitsToRecords(List<ChatMessageRecord> records, Integer maxMessages, Integer maxTokens) {
        if (records == null || records.isEmpty()) {
            return records;
        }

        // Use dynamic parameters or fall back to config
        int effectiveMaxMessages = maxMessages != null ? maxMessages : properties.getMaxMessages();
        int effectiveMaxTokens = maxTokens != null ? maxTokens : properties.getMaxTokens();

        log.debug("Applying limits to records: maxMessages={}, maxTokens={} (dynamic: {}, {})",
            effectiveMaxMessages, effectiveMaxTokens, maxMessages, maxTokens);

        List<ChatMessageRecord> limited = records;

        // Apply strategy-based limiting
        if (properties.getStrategy() == LightAiChatMemoryProperties.RetentionStrategy.KEEP_SYSTEM_AND_RECENT) {
            limited = applyKeepSystemAndRecentToRecords(limited, effectiveMaxMessages);
        } else {
            limited = applyKeepRecentToRecords(limited, effectiveMaxMessages);
        }

        // Apply token limit if configured
        if (effectiveMaxTokens > 0) {
            limited = applyTokenLimitToRecords(limited, effectiveMaxTokens);
        }

        if (limited.size() < records.size()) {
            log.debug("Limited history records from {} to {} messages", records.size(), limited.size());
        }

        return limited;
    }

    /**
     * Keep most recent N message records
     */
    private List<ChatMessageRecord> applyKeepRecentToRecords(List<ChatMessageRecord> records, int maxMessages) {
        if (records.size() <= maxMessages) {
            return records;
        }

        return new ArrayList<>(records.subList(records.size() - maxMessages, records.size()));
    }

    /**
     * Keep system messages + most recent N user/assistant message records
     */
    private List<ChatMessageRecord> applyKeepSystemAndRecentToRecords(List<ChatMessageRecord> records, int maxMessages) {
        List<ChatMessageRecord> systemRecords = new ArrayList<>();
        List<ChatMessageRecord> otherRecords = new ArrayList<>();

        for (ChatMessageRecord record : records) {
            if ("system".equals(record.getType())) {
                systemRecords.add(record);
            } else {
                otherRecords.add(record);
            }
        }

        int availableSlots = maxMessages - systemRecords.size();

        if (availableSlots <= 0) {
            log.warn("System messages exceed max messages limit, keeping only system messages");
            return systemRecords;
        }

        if (otherRecords.size() <= availableSlots) {
            List<ChatMessageRecord> result = new ArrayList<>(systemRecords);
            result.addAll(otherRecords);
            return result;
        }

        List<ChatMessageRecord> recentOthers = otherRecords.subList(
            otherRecords.size() - availableSlots,
            otherRecords.size()
        );

        List<ChatMessageRecord> result = new ArrayList<>(systemRecords);
        result.addAll(recentOthers);
        return result;
    }

    /**
     * Apply token limit to message records (simple estimation based on content length)
     */
    private List<ChatMessageRecord> applyTokenLimitToRecords(List<ChatMessageRecord> records, int maxTokens) {
        int estimatedTokens = 0;
        List<ChatMessageRecord> result = new ArrayList<>();

        // Process records in reverse order (keep most recent)
        for (int i = records.size() - 1; i >= 0; i--) {
            ChatMessageRecord record = records.get(i);
            int recordTokens = estimateTokensFromRecord(record);

            if (estimatedTokens + recordTokens > maxTokens && !result.isEmpty()) {
                break;
            }

            result.add(0, record);
            estimatedTokens += recordTokens;
        }

        return result;
    }

    /**
     * Estimate tokens for a message record (rough approximation: 1 token ≈ 4 characters)
     */
    private int estimateTokensFromRecord(ChatMessageRecord record) {
        String content = record.getContent();
        if (content == null) {
            return 0;
        }
        return content.length() / 4;
    }
}
