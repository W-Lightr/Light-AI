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
package cn.lightr.ai.agent.model;

import lombok.Data;
import org.springframework.ai.chat.messages.AssistantMessage;

import java.util.List;

/**
 * Agent streaming result (JManus-aligned)
 * Represents the result of streaming LLM response processing
 *
 * @author Lightr
 */
@Data
public class AgentStreamingResult {

    /**
     * Tool calls from the response
     */
    private List<AssistantMessage.ToolCall> toolCalls;

    /**
     * Text response from LLM
     */
    private String responseText;

    /**
     * Reasoning/thinking content from thinking models (e.g., DeepSeek R1)
     * Stored in AssistantMessage.metadata as "thinking"
     */
    private String reasoningText;

    /**
     * Input token count
     */
    private int inputTokenCount;

    /**
     * Output token count
     */
    private int outputTokenCount;

    /**
     * Default constructor
     */
    public AgentStreamingResult() {
    }

    /**
     * Constructor with all fields
     *
     * @param toolCalls Tool calls
     * @param responseText Response text
     * @param reasoningText Reasoning/thinking content
     * @param inputTokenCount Input token count
     * @param outputTokenCount Output token count
     */
    public AgentStreamingResult(List<AssistantMessage.ToolCall> toolCalls,
                                 String responseText,
                                 String reasoningText,
                                 int inputTokenCount,
                                 int outputTokenCount) {
        this.toolCalls = toolCalls;
        this.responseText = responseText;
        this.reasoningText = reasoningText;
        this.inputTokenCount = inputTokenCount;
        this.outputTokenCount = outputTokenCount;
    }

    /**
     * Check if there are tool calls
     *
     * @return true if has tool calls
     */
    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }

    /**
     * Check if there is reasoning content
     *
     * @return true if has reasoning
     */
    public boolean hasReasoning() {
        return reasoningText != null && !reasoningText.isEmpty();
    }

    /**
     * Get number of tool calls
     *
     * @return Number of tool calls
     */
    public int getToolCallCount() {
        return toolCalls != null ? toolCalls.size() : 0;
    }

    /**
     * Get total token count
     *
     * @return Total tokens
     */
    public int getTotalTokenCount() {
        return inputTokenCount + outputTokenCount;
    }
}