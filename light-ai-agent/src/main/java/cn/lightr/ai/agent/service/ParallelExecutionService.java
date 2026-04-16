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
import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.agent.tool.ToolCallBackContext;
import cn.lightr.ai.agent.tool.ToolContext;
import cn.lightr.ai.agent.tool.ToolExecuteResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Parallel execution service (JManus-aligned)
 * Handles parallel tool execution when possible
 *
 * @author Lightr
 */
@Slf4j
public class ParallelExecutionService {

    private final AgentProperties properties;
    private final ExecutorService executorService;

    /**
     * Constructor
     *
     * @param properties Agent properties
     */
    public ParallelExecutionService(AgentProperties properties) {
        this.properties = properties;
        this.executorService = Executors.newFixedThreadPool(5);
    }

    /**
     * Check if tools can be executed in parallel
     *
     * @param toolCalls Tool calls to check
     * @return true if can execute in parallel
     */
    public boolean canExecuteParallel(List<AssistantMessage.ToolCall> toolCalls) {
        if (!properties.isParallelToolCalls()) {
            return false;
        }

        if (toolCalls == null || toolCalls.size() <= 1) {
            return false;
        }

        // Check for tools that require serial execution
        for (AssistantMessage.ToolCall call : toolCalls) {
            String toolName = call.name();
            // Tools that require user input should be serial
            if (toolName.contains("form_input") || toolName.contains("user_input")) {
                return false;
            }
        }

        return true;
    }

    /**
     * Execute tools in parallel (supports MCP tools)
     *
     * @param toolCalls Tool calls to execute
     * @param toolContextMap Map of tool contexts
     * @param mcpToolCallbacks MCP tool callbacks
     * @param context Tool context
     * @return List of execution results
     */
    public CompletableFuture<List<ToolExecuteResult>> executeToolsInParallel(
            List<AssistantMessage.ToolCall> toolCalls,
            Map<String, ToolCallBackContext> toolContextMap,
            List<ToolCallback> mcpToolCallbacks,
            ToolContext context) {

        List<CompletableFuture<ToolExecuteResult>> futures = new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            CompletableFuture<ToolExecuteResult> future = CompletableFuture.supplyAsync(() -> {
                return executeSingleTool(toolCall, toolContextMap, mcpToolCallbacks, context);
            }, executorService);

            futures.add(future);
        }

        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
            .thenApply(v -> {
                List<ToolExecuteResult> results = new ArrayList<>();
                for (CompletableFuture<ToolExecuteResult> future : futures) {
                    try {
                        results.add(future.join());
                    } catch (Exception e) {
                        log.error("Error getting tool result", e);
                        results.add(ToolExecuteResult.error(e.getMessage()));
                    }
                }
                return results;
            });
    }

    /**
     * Execute a single tool (supports MCP tools)
     *
     * @param toolCall Tool call
     * @param toolContextMap Map of tool contexts
     * @param mcpToolCallbacks MCP tool callbacks
     * @param context Tool context
     * @return Execution result
     */
    public ToolExecuteResult executeSingleTool(
            AssistantMessage.ToolCall toolCall,
            Map<String, ToolCallBackContext> toolContextMap,
            List<ToolCallback> mcpToolCallbacks,
            ToolContext context) {

        String toolName = toolCall.name();
        String arguments = toolCall.arguments();

        log.debug("Executing tool: {} with arguments: {}", toolName, arguments);

        // Check if this is an MCP tool
        if (mcpToolCallbacks != null) {
            for (ToolCallback mcpCallback : mcpToolCallbacks) {
                if (mcpCallback.getToolDefinition().name().equals(toolName)) {
                    try {
                        log.info("Executing MCP tool: {}", toolName);
                        String result = mcpCallback.call(arguments);
                        log.info("MCP tool {} executed successfully", toolName);
                        return ToolExecuteResult.success(result);
                    } catch (Exception e) {
                        log.error("Error executing MCP tool: {}", toolName, e);
                        return ToolExecuteResult.error("MCP tool error: " + e.getMessage());
                    }
                }
            }
        }

        // Regular tool execution
        ToolCallBackContext toolContext = toolContextMap.get(toolName);
        if (toolContext == null) {
            log.error("Tool not found: {}", toolName);
            return ToolExecuteResult.error("Tool not found: " + toolName);
        }

        try {
            ToolCallBiFunctionDef<?> tool = toolContext.getFunctionInstance();
            Object input = parseInput(tool, arguments);
            @SuppressWarnings("unchecked")
            ToolExecuteResult result = ((ToolCallBiFunctionDef<Object>) tool).apply(input, context);
            return result;

        } catch (Exception e) {
            log.error("Error executing tool: {}", toolName, e);
            return ToolExecuteResult.error(e.getMessage());
        }
    }

    /**
     * Parse input for tool
     */
    private Object parseInput(ToolCallBiFunctionDef<?> tool, String arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return null;
        }

        Class<?> inputType = tool.getInputType();
        if (inputType == null || inputType == Void.class) {
            return null;
        }

        if (inputType == String.class) {
            return arguments;
        }

        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(arguments, inputType);
        } catch (Exception e) {
            log.warn("Failed to parse tool input: {}", arguments, e);
            return arguments;
        }
    }

    /**
     * Shutdown executor service
     */
    public void shutdown() {
        executorService.shutdown();
        log.debug("ParallelExecutionService shutdown");
    }
}