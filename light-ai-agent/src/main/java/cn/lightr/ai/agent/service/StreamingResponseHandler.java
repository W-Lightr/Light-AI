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

import cn.lightr.ai.agent.model.AgentStreamingResult;
import cn.lightr.ai.core.message.StreamChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Streaming response handler (JManus-aligned)
 * Handles streaming LLM responses with proper chunk processing
 * Supports light-ai-core StreamChunk format
 *
 * @author Lightr
 */
@Slf4j
public class StreamingResponseHandler {

    /**
     * Process streaming response from light-ai-core
     *
     * @param responseFlux Response flux of StreamChunk
     * @param agentName Agent name (for logging)
     * @param planId Plan ID (for logging)
     * @param isDebugMode Debug mode flag
     * @param enableEarlyTermination Enable early termination for tool calls
     * @param inputTokenCount Input token count
     * @return Streaming result
     */
    public AgentStreamingResult processStreamChunks(
            Flux<StreamChunk> responseFlux,
            String agentName,
            String planId,
            boolean isDebugMode,
            boolean enableEarlyTermination,
            int inputTokenCount) {

        StringBuilder contentBuilder = new StringBuilder();
        StringBuilder reasoningBuilder = new StringBuilder();
        int outputTokenCount = 0;

        try {
            // Process all chunks
            List<StreamChunk> chunks = responseFlux.collectList().block();

            if (chunks != null) {
                for (StreamChunk chunk : chunks) {
                    // Extract content
                    String content = chunk.getContent();
                    if (content != null && !content.isEmpty()) {
                        contentBuilder.append(content);
                    }

                    // Extract reasoning/thinking content (for thinking models like DeepSeek R1)
                    String reasoning = chunk.getReasoning();
                    if (reasoning != null && !reasoning.isEmpty()) {
                        reasoningBuilder.append(reasoning);
                    }

                    // Extract token usage (from last chunk)
                    if (chunk.getUsage() != null) {
                        outputTokenCount = chunk.getUsage().getCompletionTokens() != null
                            ? chunk.getUsage().getCompletionTokens()
                            : 0;
                    }
                }

                // Aggregate tool calls from all chunks (tool calls may be split across chunks)
                List<AssistantMessage.ToolCall> toolCalls = aggregateToolCalls(chunks);

                log.info("Agent {} streaming completed: {} tokens in, {} tokens out, {} tool calls",
                    agentName, inputTokenCount, outputTokenCount, toolCalls.size());

                if (isDebugMode) {
                    if (contentBuilder.length() > 0) {
                        log.debug("Agent {} content: {}", agentName, contentBuilder);
                    }
                    if (reasoningBuilder.length() > 0) {
                        log.debug("Agent {} reasoning: {}", agentName, reasoningBuilder);
                    }
                }

                return new AgentStreamingResult(toolCalls, contentBuilder.toString(), reasoningBuilder.toString(), inputTokenCount, outputTokenCount);
            }

        } catch (Exception e) {
            log.error("Error processing streaming response for agent {}", agentName, e);
        }

        return new AgentStreamingResult(new ArrayList<>(), contentBuilder.toString(), reasoningBuilder.toString(), inputTokenCount, outputTokenCount);
    }

    /**
     * Extract tool calls from StreamChunk
     */
    private List<AssistantMessage.ToolCall> extractToolCallsFromChunk(StreamChunk chunk) {
        if (chunk == null || chunk.getChoices() == null || chunk.getChoices().isEmpty()) {
            return null;
        }

        StreamChunk.Choice choice = chunk.getChoices().get(0);
        if (choice == null || choice.getDelta() == null) {
            return null;
        }

        List<StreamChunk.ToolCall> coreToolCalls = choice.getDelta().getToolCalls();
        if (coreToolCalls == null || coreToolCalls.isEmpty()) {
            return null;
        }

        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        for (StreamChunk.ToolCall tc : coreToolCalls) {
            if (tc != null && tc.getFunction() != null) {
                AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                    tc.getId() != null ? tc.getId() : java.util.UUID.randomUUID().toString(),
                    tc.getType() != null ? tc.getType() : "function",
                    tc.getFunction().getName(),
                    tc.getFunction().getArguments() != null ? tc.getFunction().getArguments() : "{}"
                );
                result.add(toolCall);
            }
        }

        return result.isEmpty() ? null : result;
    }

    /**
     * Aggregate tool calls from multiple chunks
     * Tool calls in streaming mode may be split across multiple chunks
     *
     * @param chunks All stream chunks
     * @return Aggregated tool calls
     */
    public List<AssistantMessage.ToolCall> aggregateToolCalls(List<StreamChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return new ArrayList<>();
        }

        // Tool call ID -> aggregated data
        Map<String, ToolCallAggregator> aggregators = new HashMap<>();

        for (StreamChunk chunk : chunks) {
            if (chunk.getChoices() == null || chunk.getChoices().isEmpty()) {
                continue;
            }

            StreamChunk.Choice choice = chunk.getChoices().get(0);
            if (choice == null || choice.getDelta() == null) {
                continue;
            }

            List<StreamChunk.ToolCall> deltaToolCalls = choice.getDelta().getToolCalls();
            if (deltaToolCalls == null) {
                continue;
            }

            for (StreamChunk.ToolCall tc : deltaToolCalls) {
                if (tc == null) continue;

                String id = tc.getId();
                ToolCallAggregator aggregator = aggregators.computeIfAbsent(
                    id,
                    k -> new ToolCallAggregator(id)
                );

                if (tc.getFunction() != null) {
                    if (tc.getFunction().getName() != null) {
                        aggregator.name = tc.getFunction().getName();
                    }
                    if (tc.getFunction().getArguments() != null) {
                        aggregator.arguments.append(tc.getFunction().getArguments());
                    }
                }
            }
        }

        // Convert to Spring AI ToolCall format
        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        for (ToolCallAggregator agg : aggregators.values()) {
            AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                agg.id,
                "function",
                agg.name != null ? agg.name : "unknown",
                agg.arguments.toString()
            );
            result.add(toolCall);
        }

        return result;
    }

    /**
     * Helper class for aggregating tool calls across chunks
     */
    private static class ToolCallAggregator {
        String id;
        String name;
        StringBuilder arguments = new StringBuilder();

        ToolCallAggregator(String id) {
            this.id = id;
        }
    }
}