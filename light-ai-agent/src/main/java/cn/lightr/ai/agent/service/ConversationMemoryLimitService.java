/*
 * Copyright 2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cn.lightr.ai.agent.service;

import cn.lightr.ai.agent.config.AgentProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversation memory limit service (JManus-aligned)
 * Manages memory compression and token limits for agent conversations
 *
 * @author Lightr
 */
@Slf4j
public class ConversationMemoryLimitService {

    private final AgentProperties properties;

    /**
     * Constructor
     *
     * @param properties Agent properties
     */
    public ConversationMemoryLimitService(AgentProperties properties) {
        this.properties = properties;
    }

    /**
     * Check and compress memory if needed
     *
     * @param messages List of messages
     * @return Compressed list of messages
     */
    public List<Message> checkAndCompressIfNeeded(List<Message> messages) {
        int currentTokens = calculateTotalTokens(messages);
        int maxTokens = properties.getMemoryLimitTokens();
        double threshold = properties.getMemoryCompressionThreshold();

        if (currentTokens > maxTokens * threshold) {
            log.debug("Memory compression triggered: {} tokens > {} threshold",
                currentTokens, (int)(maxTokens * threshold));
            return compressMemory(messages, (int)(maxTokens * properties.getMemoryRetentionRatio()));
        }

        return messages;
    }

    /**
     * Force compress agent memory
     * Used when loop detection triggers
     *
     * @param messages List of messages
     * @return Compressed list of messages
     */
    public List<Message> forceCompressAgentMemory(List<Message> messages) {
        int targetTokens = (int)(properties.getMemoryLimitTokens() * 0.3);
        log.info("Force compressing agent memory to {} tokens", targetTokens);
        return compressMemory(messages, targetTokens);
    }

    /**
     * Calculate total tokens for messages
     *
     * @param messages List of messages
     * @return Token count
     */
    public int calculateTotalTokens(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }

        // Simple estimation: ~4 chars per token on average
        int totalChars = messages.stream()
            .mapToInt(m -> m.getText() != null ? m.getText().length() : 0)
            .sum();

        return totalChars / 4;
    }

    /**
     * Compress memory to target tokens
     *
     * @param messages List of messages
     * @param targetTokens Target token count
     * @return Compressed list
     */
    private List<Message> compressMemory(List<Message> messages, int targetTokens) {
        if (messages == null || messages.size() <= 2) {
            return messages;
        }

        List<Message> compressed = new ArrayList<>();

        // Keep system messages
        messages.stream()
            .filter(m -> m instanceof org.springframework.ai.chat.messages.SystemMessage)
            .forEach(compressed::add);

        // Keep recent messages (last ~30%)
        int retainCount = Math.max(2, messages.size() / 3);
        int startIndex = messages.size() - retainCount;

        for (int i = startIndex; i < messages.size(); i++) {
            Message m = messages.get(i);
            // Skip system messages (already added)
            if (!(m instanceof org.springframework.ai.chat.messages.SystemMessage)) {
                compressed.add(m);
            }
        }

        log.info("Compressed memory: {} -> {} messages", messages.size(), compressed.size());
        return compressed;
    }

    /**
     * Check if memory is approaching limit
     *
     * @param messages List of messages
     * @return true if approaching limit
     */
    public boolean isMemoryApproachingLimit(List<Message> messages) {
        int currentTokens = calculateTotalTokens(messages);
        int maxTokens = properties.getMemoryLimitTokens();
        return currentTokens > maxTokens * 0.5;
    }
}