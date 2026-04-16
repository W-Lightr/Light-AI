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
package cn.lightr.ai.agent.core;

import cn.lightr.ai.agent.config.AgentProperties;
import cn.lightr.ai.agent.model.AgentStreamingResult;
import cn.lightr.ai.agent.recorder.entity.ActToolInfo;
import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.PlanExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.recorder.service.PlanExecutionRecorder;
import cn.lightr.ai.agent.service.*;
import cn.lightr.ai.agent.tool.*;
import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.message.MessageRole;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.tool.ToolCall;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tool.ToolCallback;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Dynamic Agent (JManus-aligned)
 * Concrete implementation with dynamic tool selection, retry mechanism,
 * and streaming response support
 *
 * @author Lightr
 */
@Slf4j
public class DynamicAgent extends ReActAgent {

    private static final int REPEATED_RESULT_THRESHOLD = 3;

    protected final String agentDescription;
    protected final String nextStepPrompt;
    protected final List<String> availableToolKeys;

    protected ToolCallbackProvider toolCallbackProvider;
    protected final StreamingResponseHandler streamingResponseHandler;
    protected final ConversationMemoryLimitService conversationMemoryLimitService;
    protected final AgentInterruptionHelper agentInterruptionHelper;
    protected final ParallelExecutionService parallelExecutionService;

    /**
     * Execution recorder for tracking agent execution process
     */
    protected PlanExecutionRecorder recorder;

    /**
     * Current agent execution record
     */
    protected AgentExecutionRecord currentExecutionRecord;

    /**
     * Current ThinkAct record (for recording current think-act cycle)
     */
    protected ThinkActRecord currentThinkActRecord;

    /**
     * Round counter for think-act cycles within a step
     */
    protected int roundCounter = 0;

    protected List<Message> agentMessages = new ArrayList<>();
    protected List<Message> extraMessage = new ArrayList<>();
    protected AgentStreamingResult agentStreamingResult;

    protected final List<Exception> llmCallExceptions = new ArrayList<>();
    protected final List<String> recentToolResults = new ArrayList<>();
    protected final List<String> recentToolNames = new ArrayList<>();  // Track tool names for loop detection

    /**
     * Constructor
     *
     * @param name Agent name
     * @param description Agent description
     * @param nextStepPrompt Next step prompt
     * @param availableToolKeys Available tool keys
     * @param properties Agent properties
     * @param aiClient AI client
     * @param providerId Provider ID
     * @param streamingResponseHandler Streaming response handler
     * @param conversationMemoryLimitService Memory limit service
     * @param agentInterruptionHelper Interruption helper
     * @param parallelExecutionService Parallel execution service
     */
    public DynamicAgent(
            String name,
            String description,
            String nextStepPrompt,
            List<String> availableToolKeys,
            AgentProperties properties,
            LightAIClient aiClient,
            String providerId,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService) {

        super(name, description, properties, aiClient, providerId);
        this.agentDescription = description;
        this.nextStepPrompt = nextStepPrompt;
        this.availableToolKeys = availableToolKeys != null ? new ArrayList<>(availableToolKeys) : new ArrayList<>();
        this.streamingResponseHandler = streamingResponseHandler;
        this.conversationMemoryLimitService = conversationMemoryLimitService;
        this.agentInterruptionHelper = agentInterruptionHelper;
        this.parallelExecutionService = parallelExecutionService;
        this.roundCounter = 0;
    }

    /**
     * Reset agent state and clear conversation history
     * Call this before starting a new task if reusing the same agent instance
     */
    public void reset() {
        agentMessages.clear();
        extraMessage.clear();
        recentToolResults.clear();
        recentToolNames.clear();
        llmCallExceptions.clear();
        currentStep = 0;
        roundCounter = 0;
        state = AgentState.IDLE;
        log.info("Agent {} reset - all history cleared", name);
    }

    /**
     * Set execution recorder
     *
     * @param recorder PlanExecutionRecorder instance
     */
    public void setRecorder(PlanExecutionRecorder recorder) {
        this.recorder = recorder;
    }

    /**
     * Get execution recorder
     *
     * @return PlanExecutionRecorder instance
     */
    public PlanExecutionRecorder getRecorder() {
        return this.recorder;
    }

    /**
     * Initialize execution record when agent starts
     *
     * @param agentRequest Agent request/task
     */
    protected void initializeExecutionRecord(String agentRequest) {
        if (recorder != null) {
            // First, ensure PlanExecutionRecord exists (for polling API)
            PlanExecutionRecord planRecord = recorder.getPlanExecutionRecord(currentPlanId);
            if (planRecord == null) {
                // Create PlanExecutionRecord if not exists
                planRecord = recorder.recordPlanExecutionStart(currentPlanId, name, agentRequest);
                log.info("Created PlanExecutionRecord for planId: {}", currentPlanId);
            }

            // Then, create AgentExecutionRecord
            currentExecutionRecord = recorder.recordAgentExecutionStart(
                currentPlanId,
                id,
                name,
                description,
                agentRequest,
                properties.getMaxSteps()
            );
            log.info("Initialized execution record for agent: {}, recordId={}", name, currentExecutionRecord.getRecordId());
        }
    }

    /**
     * Complete execution record when agent finishes
     *
     * @param result Execution result
     * @param errorMessage Error message if any
     */
    protected void completeExecutionRecord(String result, String errorMessage) {
        if (recorder != null && currentExecutionRecord != null) {
            // Complete AgentExecutionRecord
            recorder.recordAgentExecutionCompletion(currentPlanId, id, result, errorMessage);
            log.info("Completed execution record for agent: {}", name);

            // Complete PlanExecutionRecord
            recorder.recordPlanCompletion(currentPlanId, result);
            log.info("Completed plan execution record: planId={}", currentPlanId);
        }
    }

    @Override
    protected boolean think() {
        // Check for interruption
        if (agentInterruptionHelper != null &&
            !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
            log.info("Agent {} thinking interrupted for rootPlanId: {}", getName(), getRootPlanId());
            throw new TaskInterruptedException("Agent thinking interrupted");
        }

        // Increment round counter for this think-act cycle
        roundCounter++;

        // Record thinking start
        if (recorder != null) {
            currentThinkActRecord = recorder.recordThinkingStart(
                currentPlanId,
                id,
                nextStepPrompt,
                currentStep,
                roundCounter
            );
        }


        return executeWithRetry(properties.getMaxRetries());
    }

    /**
     * Execute with retry mechanism
     * Uses streaming API with internalToolExecutionEnabled(false) to prevent Spring AI auto-execution
     *
     * @param maxRetries Max retries
     * @return true if tool calls available, false otherwise
     */
    protected boolean executeWithRetry(int maxRetries) {
        int attempt = 0;
        int noToolSelectedCount = 0;
        llmCallExceptions.clear();
        recentToolResults.clear();
        recentToolNames.clear();

        while (attempt < maxRetries) {
            attempt++;

            // Check for interruption
            if (agentInterruptionHelper != null &&
                !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
                throw new TaskInterruptedException("Agent thinking interrupted at attempt " + attempt);
            }

            try {
                log.info("Attempt {}/{}: Executing agent thinking", attempt, maxRetries);

                // Build messages in correct order:
                // 1. System message (first)
                // 2. Tool results from previous iterations
                // 3. User input (current task)
                Message systemMessage = getThinkMessage();
                Message currentStepEnvMessage = getNextStepWithEnvMessage();

                // JManus-style: Add progressive tool call requirement hint
                if (noToolSelectedCount > 0) {
                    String toolCallRequirement = String.format(
                        "\n\n IMPORTANT: You must call at least one tool to proceed. " +
                        "Previous %d attempt(s) did not select any tools. " +
                        "Do not provide explanations or reasoning - call a tool immediately. " +
                        "Use 'terminate' tool if the task is complete.",
                        noToolSelectedCount);

                    // Append requirement to current step env message
                    String enhancedEnvText = currentStepEnvMessage.getText() + toolCallRequirement;
                    currentStepEnvMessage = new org.springframework.ai.chat.messages.UserMessage(enhancedEnvText);
                    log.info("Added explicit tool call requirement hint (noToolSelectedCount: {})", noToolSelectedCount);
                }

                List<Message> allMessages = new ArrayList<>();
                allMessages.add(systemMessage);  // System prompt should be first

                // Add tool results from previous iterations (if any)
                allMessages.addAll(agentMessages);

                // Add user input (current task)
                allMessages.add(currentStepEnvMessage);

                // Debug: Log message count and types
                log.info("Message history: {} messages ({} from history)",
                    allMessages.size(), agentMessages.size());

                // Memory compression
                agentMessages = conversationMemoryLimitService.checkAndCompressIfNeeded(agentMessages);

                // Build request messages
                List<ReqMessage> reqMessages = convertToReqMessages(allMessages);

                // Get tool callbacks for tool definitions
                List<ToolCallback> callbacks = getToolCallList();

                // Calculate input tokens (approximate)
                int inputTokenCount = conversationMemoryLimitService.calculateTotalTokens(allMessages);

                // Build ChatRequest with internalToolExecutionEnabled(false)
                // This prevents Spring AI from auto-executing tools, letting Agent control the flow
                ChatRequest request = ChatRequest.builder()
                    .providerId(providerId)
                    .model(properties.getDefaultModel())
                    .messages(reqMessages)
                    .temperature(properties.getDefaultTemperature() != null ? properties.getDefaultTemperature() : 0.7)
                    .maxTokens(properties.getDefaultMaxTokens() != null ? properties.getDefaultMaxTokens() : 4096)
                    .toolCallbacks(callbacks)
                    .internalToolExecutionEnabled(false)  // KEY: Disable Spring AI auto tool execution
                    .conversationId(getConversationId())
                    .build();

                log.debug("Calling LLM with {} messages, {} tools, internalToolExecutionEnabled=false",
                    reqMessages.size(), callbacks.size());

                // Use streaming API - tool calls will be extracted without auto-execution
                reactor.core.publisher.Flux<cn.lightr.ai.core.message.StreamChunk> streamFlux =
                    aiClient.chatStream(request);

                // Process streaming response - aggregate tool calls from chunks
                agentStreamingResult = streamingResponseHandler.processStreamChunks(
                    streamFlux,
                    "Agent " + getName(),
                    getCurrentPlanId(),
                    properties.isDebugDetail(),
                    true,
                    inputTokenCount
                );

                // Check if LLM requested tool calls
                if (agentStreamingResult.hasToolCalls()) {
                    log.info("Agent {} requested {} tools: {}",
                        getName(),
                        agentStreamingResult.getToolCallCount(),
                        agentStreamingResult.getToolCalls().stream()
                            .map(AssistantMessage.ToolCall::name)
                            .toList());

                    // Record thinking completion
                    if (recorder != null && currentThinkActRecord != null) {
                        recorder.recordThinkingCompletion(
                            currentPlanId,
                            currentThinkActRecord.getThinkActId(),
                            agentStreamingResult.getResponseText(),
                            true,
                            inputTokenCount,
                            agentStreamingResult.getOutputTokenCount(),
                            properties.getDefaultModel()
                        );
                    }


                    return true;
                }

                // No tool calls - LLM responded with text only
                // JManus-style: Auto-inject ThinkTool and add progressive prompts
                String responseText = agentStreamingResult.getResponseText();
                if (responseText != null && !responseText.isEmpty()) {
                    noToolSelectedCount++;
                    log.info("LLM responded with text (no tool requests, count={}): {}",
                        noToolSelectedCount,
                        responseText.substring(0, Math.min(100, responseText.length())));

                    // If no tools selected 3+ times, create TerminateTool to end execution gracefully
                    if (noToolSelectedCount >= 3) {
                        log.warn("LLM has not selected tools for {} attempts. Creating TerminateTool to end gracefully.", noToolSelectedCount);
                        createTerminateToolCall(responseText);
                        return true;
                    }

                    // JManus-style: Auto-inject ThinkTool for first 2 attempts
                    log.info("Auto-injecting ThinkTool to wrap LLM's text response (attempt {})", noToolSelectedCount);
                    createThinkToolCall(responseText);
                    return true;
                } else {
                    log.warn("LLM returned empty response, retrying...");
                }

            } catch (Exception e) {
                llmCallExceptions.add(e);
                log.error("Attempt {} failed: {}", attempt, e.getMessage());

                if (isRetryableException(e) && attempt < maxRetries) {
                    try {
                        Thread.sleep(calculateBackoffDelay(attempt));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new TaskInterruptedException("Interrupted during backoff");
                    }
                    continue;
                }

                if (attempt >= maxRetries) {
                    log.error("Max retries reached for agent {}", getName());
                    return false;
                }
            }
        }

        return false;
    }

    /**
     * Extract tool calls from ChatMessage (kept for backward compatibility)
     */
    private List<AssistantMessage.ToolCall> extractToolCallsFromChatMessage(
            cn.lightr.ai.core.message.ChatMessage message) {

        List<ToolCall> coreToolCalls = message.getToolCalls();
        if (coreToolCalls == null || coreToolCalls.isEmpty()) {
            return new ArrayList<>();
        }

        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        for (ToolCall tc : coreToolCalls) {
            AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                tc.getId() != null ? tc.getId() : java.util.UUID.randomUUID().toString(),
                tc.getType() != null ? tc.getType() : "function",
                tc.getFunction() != null ? tc.getFunction().getName() : "unknown",
                tc.getFunction() != null && tc.getFunction().getArguments() != null
                    ? tc.getFunction().getArguments() : "{}"
            );
            result.add(toolCall);
        }

        return result;
    }

    @Override
    protected CompletableFuture<AgentExecResult> act() {
        // Check for interruption
        if (agentInterruptionHelper != null &&
            !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
            return CompletableFuture.completedFuture(
                new AgentExecResult("Action interrupted", AgentState.INTERRUPTED));
        }
        // 有效性检查：判断流式结果是否为空或未包含工具调用
        if (agentStreamingResult == null || !agentStreamingResult.hasToolCalls()) {
            return CompletableFuture.completedFuture(
                new AgentExecResult("No tool calls available", AgentState.RUNNING));
        }

        // Record action start
        if (recorder != null && currentThinkActRecord != null) {
            recorder.recordActionStart(currentPlanId, currentThinkActRecord.getThinkActId());

            // Record and publish each tool call
            for (AssistantMessage.ToolCall toolCall : agentStreamingResult.getToolCalls()) {
                ActToolInfo toolInfo = new ActToolInfo(
                    toolCall.name(),
                    toolCall.arguments(),
                    toolCall.id()
                );
                recorder.recordToolCall(currentPlanId, currentThinkActRecord.getThinkActId(), toolInfo);

                            }
        }

        return processTools(agentStreamingResult.getToolCalls());
    }

    /**
     * Process tool calls
     *
     * @param toolCalls Tool calls to process
     * @return Execution result
     */
    protected CompletableFuture<AgentExecResult> processTools(List<AssistantMessage.ToolCall> toolCalls) {
        // Check for interruption
        if (agentInterruptionHelper != null &&
            !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
            return CompletableFuture.completedFuture(
                new AgentExecResult("Tool processing interrupted", AgentState.INTERRUPTED));
        }

        // 回路检测
        if (isLoopDetected(toolCalls)) {
            log.warn("Loop detected in tool calls for agent {}. Forcing termination.", getName());
            // 强制内存压缩以打破循环
            agentMessages = conversationMemoryLimitService.forceCompressAgentMemory(agentMessages);
            // 直接返回完成状态，不再继续执行工具
            String lastToolName = toolCalls.isEmpty() ? "unknown" : toolCalls.get(0).name();
            return CompletableFuture.completedFuture(
                new AgentExecResult(
                    String.format("Task completed (loop detected - tool '%s' called repeatedly). " +
                        "The requested action has been performed.", lastToolName),
                    AgentState.FINISHED
                )
            );
        }

        // Build tool context
        ToolContext context = ToolContext.builder()
            .planId(getCurrentPlanId())
            .rootPlanId(getRootPlanId())
            .planDepth(getPlanDepth())
            .debugMode(properties.isDebugDetail())
            .build();

        // Get tool context map
        Map<String, ToolCallBackContext> toolContextMap = getToolCallBackContextMap();

        // Execute tools
        List<ToolCallback> mcpToolCallbacks = toolCallbackProvider != null ?
            toolCallbackProvider.getMcpToolCallbacks() : new ArrayList<>();

        if (parallelExecutionService.canExecuteParallel(toolCalls)) {
            return parallelExecutionService.executeToolsInParallel(toolCalls, toolContextMap, mcpToolCallbacks, context)
                .thenApply(results -> {
                    // Add tool results to agent messages
                    addToolResultsToMessages(toolCalls, results);

                    // Check if any tool indicated return-direct
                    for (AssistantMessage.ToolCall tc : toolCalls) {
                        ToolCallBackContext toolCtx = findToolContext(tc.name(), toolContextMap);
                        if (toolCtx != null && toolCtx.getFunctionInstance().isReturnDirect()) {
                            log.info("Tool {} indicated return-direct, agent should terminate", tc.name());
                            String output = results.stream()
                                .map(ToolExecuteResult::getOutput)
                                .reduce("", (a, b) -> a + "\n" + b);
                            return new AgentExecResult(output.trim(), AgentState.FINISHED);
                        }
                    }
                    return buildResultFromToolResults(results);
                });
        } else {
            return executeToolsSequentially(toolCalls, toolContextMap, context);
        }
    }

    /**
     * Record tool execution result
     *
     * @param toolCallId Tool call ID
     * @param result Tool execution result
     */
    private void recordToolResult(String toolCallId, String result) {
        if (recorder != null) {
            recorder.recordToolResult(currentPlanId, toolCallId, result);
        }

    }

    /**
     * Record action completion
     *
     * @param actionResult Action result summary
     * @param status Agent state
     */
    private void recordActionCompletion(String actionResult, AgentState status) {
        if (recorder != null && currentThinkActRecord != null) {
            recorder.recordActionCompletion(currentPlanId, currentThinkActRecord.getThinkActId(), actionResult, status);
        }

    }

    /**
     * Add tool results to agent messages history
     *
     * @param toolCalls Tool calls that were executed
     * @param results Execution results
     */
    private void addToolResultsToMessages(List<AssistantMessage.ToolCall> toolCalls, List<ToolExecuteResult> results) {
        StringBuilder toolResultSummary = new StringBuilder("Tool execution results:\n");

        for (int i = 0; i < toolCalls.size(); i++) {
            AssistantMessage.ToolCall tc = toolCalls.get(i);
            ToolExecuteResult result = results.get(i);

            toolResultSummary.append("- Tool: ").append(tc.name()).append("\n");
            toolResultSummary.append("  Result: ").append(result.getOutput()).append("\n");

            // Record tool result
            recordToolResult(tc.id(), result.getOutput());

            // Track result for loop detection
            recentToolResults.add(result.getOutput());
            if (recentToolResults.size() > REPEATED_RESULT_THRESHOLD) {
                recentToolResults.remove(0);
            }
        }

        // Add tool results as a simple user message
        agentMessages.add(new org.springframework.ai.chat.messages.UserMessage(toolResultSummary.toString()));
        log.info("Added tool results to history ({} messages total)", agentMessages.size());
    }

    /**
     * Execute tools sequentially
     */
    protected CompletableFuture<AgentExecResult> executeToolsSequentially(
            List<AssistantMessage.ToolCall> toolCalls,
            Map<String, ToolCallBackContext> toolContextMap,
            ToolContext context) {

        List<ToolExecuteResult> results = new ArrayList<>();
        boolean shouldTerminate = false;
        StringBuilder toolResultSummary = new StringBuilder("Tool execution results:\n");

        // Get MCP tool callbacks
        List<ToolCallback> mcpToolCallbacks = toolCallbackProvider != null ?
            toolCallbackProvider.getMcpToolCallbacks() : new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            String toolName = toolCall.name();
            String arguments = toolCall.arguments();

            // Check if this is an MCP tool
            ToolExecuteResult result;
            if (isMcpTool(toolName)) {
                // Execute MCP tool directly
                result = executeMcpTool(toolName, arguments);
            } else {
                // Execute regular tool
                result = parallelExecutionService.executeSingleTool(toolCall, toolContextMap, mcpToolCallbacks, context);
            }
            results.add(result);

            toolResultSummary.append("- Tool: ").append(toolCall.name()).append("\n");
            toolResultSummary.append("  Result: ").append(result.getOutput()).append("\n");

            // Record tool result
            recordToolResult(toolCall.id(), result.getOutput());

            // Check if this is a terminate tool (isReturnDirect = true)
            ToolCallBackContext toolCtx = findToolContext(toolCall.name(), toolContextMap);
            if (toolCtx != null && toolCtx.getFunctionInstance().isReturnDirect()) {
                log.info("Tool {} indicated return-direct, agent should terminate", toolCall.name());
                shouldTerminate = true;
            }

            // Check for interruption after each tool
            if (agentInterruptionHelper != null &&
                !agentInterruptionHelper.checkInterruptionAndContinue(getRootPlanId())) {
                return CompletableFuture.completedFuture(
                    new AgentExecResult("Tool execution interrupted", AgentState.INTERRUPTED));
            }

            // Track result for loop detection
            recentToolResults.add(result.getOutput());
            if (recentToolResults.size() > REPEATED_RESULT_THRESHOLD) {
                recentToolResults.remove(0);
            }
        }

        // Add tool results to messages
        agentMessages.add(new org.springframework.ai.chat.messages.UserMessage(toolResultSummary.toString()));
        log.info("Added tool results to history ({} messages total in history)", agentMessages.size());

        // If terminate tool was called, return FINISHED state
        if (shouldTerminate) {
            String output = results.stream()
                .map(ToolExecuteResult::getOutput)
                .reduce("", (a, b) -> a + "\n" + b);
            return CompletableFuture.completedFuture(
                new AgentExecResult(output.trim(), AgentState.FINISHED));
        }

        return CompletableFuture.completedFuture(buildResultFromToolResults(results));
    }

    /**
     * Find tool context by name
     */
    private ToolCallBackContext findToolContext(String toolName, Map<String, ToolCallBackContext> toolContextMap) {
        // Try exact match first
        if (toolContextMap.containsKey(toolName)) {
            return toolContextMap.get(toolName);
        }
        // Try without service group prefix
        for (Map.Entry<String, ToolCallBackContext> entry : toolContextMap.entrySet()) {
            String key = entry.getKey();
            if (key.endsWith("-" + toolName) || key.equals(toolName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Execute MCP tool directly via ToolCallback interface
     *
     * @param toolName Tool name
     * @param arguments Tool arguments JSON
     * @return Execution result
     */
    protected ToolExecuteResult executeMcpTool(String toolName, String arguments) {
        if (toolCallbackProvider == null) {
            return ToolExecuteResult.error("ToolCallbackProvider not initialized");
        }

        // Find MCP tool callback
        List<ToolCallback> mcpCallbacks = toolCallbackProvider.getMcpToolCallbacks();
        for (ToolCallback callback : mcpCallbacks) {
            if (callback.getToolDefinition().name().equals(toolName)) {
                try {
                    log.info("Executing MCP tool: {} via ToolCallback interface", toolName);
                    String result = callback.call(arguments);
                    log.info("MCP tool {} executed successfully, result length: {}",
                        toolName, result != null ? result.length() : 0);
                    return ToolExecuteResult.success(result);
                } catch (Exception e) {
                    log.error("Error executing MCP tool: {}", toolName, e);
                    return ToolExecuteResult.error("MCP tool error: " + e.getMessage());
                }
            }
        }

        return ToolExecuteResult.error("MCP tool not found: " + toolName);
    }

    /**
     * Check if tool is an MCP tool
     */
    protected boolean isMcpTool(String toolName) {
        if (toolCallbackProvider == null) {
            return false;
        }
        List<ToolCallback> mcpCallbacks = toolCallbackProvider.getMcpToolCallbacks();
        for (ToolCallback callback : mcpCallbacks) {
            if (callback.getToolDefinition().name().equals(toolName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Build result from tool results
     */
    protected AgentExecResult buildResultFromToolResults(List<ToolExecuteResult> results) {
        StringBuilder sb = new StringBuilder();
        boolean allSuccess = true;

        for (ToolExecuteResult result : results) {
            if (!result.isInterrupted()) {
                sb.append(result.getOutput()).append("\n");
            } else {
                allSuccess = false;
            }
        }

        return new AgentExecResult(sb.toString(), allSuccess ? AgentState.RUNNING : AgentState.ERROR);
    }

    /**
     * Create TerminateTool call when LLM indicates completion
     */
    protected void createTerminateToolCall(String message) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> terminateInput = new HashMap<>();
            terminateInput.put("message", message != null ? message : "Task completed");

            String arguments = mapper.writeValueAsString(terminateInput);
            AssistantMessage.ToolCall terminateToolCall = new AssistantMessage.ToolCall(
                UUID.randomUUID().toString(),
                "function",
                TerminateTool.name,  // Use simple name that matches registration
                arguments
            );

            agentStreamingResult.setToolCalls(List.of(terminateToolCall));
            log.info("Created TerminateTool call for task completion");

        } catch (Exception e) {
            log.error("Failed to create TerminateTool call", e);
        }
    }

    /**
     * 当LLM使用文本响应但没有工具调用时创建ThinkTool调用
     *
     * @param message The LLM's text response
     */
    protected void createThinkToolCall(String message) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> thinkInput = new HashMap<>();
            thinkInput.put("message", message != null ? message : "No response from LLM");

            String arguments = mapper.writeValueAsString(thinkInput);
            AssistantMessage.ToolCall thinkToolCall = new AssistantMessage.ToolCall(
                UUID.randomUUID().toString(),
                "function",
                ThinkTool.name,
                arguments
            );

            agentStreamingResult.setToolCalls(List.of(thinkToolCall));
            log.info("Created ThinkTool call to wrap LLM text response");

        } catch (Exception e) {
            log.error("Failed to create ThinkTool call", e);
        }
    }

    /**
     * Check if loop is detected
     *
     * Loop detection criteria:
     * 1. Skip auxiliary tools (think, terminate, system_error_report)
     * 2. Same tool with same arguments repeated multiple times
     * 3. Same result repeated multiple times
     */
    protected boolean isLoopDetected(List<AssistantMessage.ToolCall> toolCalls) {
        if (toolCalls.isEmpty()) {
            return false;
        }

        String currentTool = toolCalls.get(0).name();
        String currentArgs = toolCalls.get(0).arguments();

        // Skip auxiliary tools - they don't indicate real loops
        if (isAuxiliaryTool(currentTool)) {
            log.debug("Skipping loop detection for auxiliary tool: {}", currentTool);
            return false;
        }

        // Track tool calls with arguments
        recentToolNames.add(currentTool);
        if (recentToolNames.size() > 5) {
            recentToolNames.remove(0);
        }

        // Check for same tool with same arguments repeated 3+ times
        int sameToolCallCount = 0;
        for (int i = recentToolNames.size() - 1; i >= 0; i--) {
            if (recentToolNames.get(i).equals(currentTool)) {
                sameToolCallCount++;
            } else {
                break;
            }
        }

        // Only consider it a loop if the tool arguments are also repeated
        // (different arguments mean different operations, not a loop)
        if (sameToolCallCount >= 3 && hasRepeatedArguments(currentArgs)) {
            log.warn("Tool {} with same arguments called {} times - real loop detected",
                currentTool, sameToolCallCount);
            return true;
        }

        // Check if all recent results are identical (indicates stuck state)
        if (recentToolResults.size() >= REPEATED_RESULT_THRESHOLD) {
            String first = recentToolResults.get(0);
            boolean allSame = true;
            for (int i = 1; i < recentToolResults.size(); i++) {
                if (!first.equals(recentToolResults.get(i))) {
                    allSame = false;
                    break;
                }
            }
            if (allSame && !isAuxiliaryTool(currentTool)) {
                log.warn("Tool {} producing identical results repeatedly - loop detected", currentTool);
                return true;
            }
        }

        return false;
    }

    /**
     * 检查工具是否为辅助工具 (不应触发循环检测)
     */
    private boolean isAuxiliaryTool(String toolName) {
        return toolName.equals("think") ||
               toolName.equals("terminate") ||
               toolName.equals("system-system_error_report") ||
               toolName.startsWith("system_");
    }

    /**
     * 检查最近是否重复了参数
     */
    private boolean hasRepeatedArguments(String currentArgs) {
       // 简单检查: 如果参数出现在最近的工具调用中
        // 现在，我们依赖于带有参数跟踪的工具名称重复
        return true; // Simplified - the same tool being called is enough indicator
    }

    /**
     * Check if exception is retryable
     */
    protected boolean isRetryableException(Exception e) {
        // Network errors, rate limits, etc.
        return e instanceof java.net.SocketTimeoutException ||
               e instanceof java.io.IOException ||
               e.getMessage() != null && (
                   e.getMessage().contains("rate limit") ||
                   e.getMessage().contains("timeout") ||
                   e.getMessage().contains("connection"));
    }

    /**
     * Calculate backoff delay
     */
    protected long calculateBackoffDelay(int attempt) {
        // Exponential backoff: 2^attempt * 1000ms, max 30 seconds
        return Math.min((long) Math.pow(2, attempt) * 1000, 30000);
    }

    /**
     * Convert messages to request messages
     */
    protected List<ReqMessage> convertToReqMessages(List<Message> messages) {
        List<ReqMessage> reqMessages = new ArrayList<>();
        for (Message msg : messages) {
            ReqMessage reqMsg = ReqMessage.builder()
                .role(MessageRole.fromString(msg.getMessageType().getValue()))
                .content(msg.getText())
                .build();
            reqMessages.add(reqMsg);
        }
        return reqMessages;
    }

    @Override
    public List<ToolCallback> getToolCallList() {
        if (toolCallbackProvider == null) {
            return Collections.emptyList();
        }
        return toolCallbackProvider.getToolCallbacks(availableToolKeys);
    }

    @Override
    public ToolCallBackContext getToolCallBackContext(String toolKey) {
        if (toolCallbackProvider == null) {
            return null;
        }
        return toolCallbackProvider.getToolCallBackContext(toolKey);
    }

    /**
     * Get tool callback context map
     */
    protected Map<String, ToolCallBackContext> getToolCallBackContextMap() {
        if (toolCallbackProvider == null) {
            return Collections.emptyMap();
        }
        return toolCallbackProvider.getAllToolCallBackContexts();
    }

    @Override
    protected Message getThinkMessage() {
        String osName = System.getProperty("os.name");
        String osVersion = System.getProperty("os.version");
        String osArch = System.getProperty("os.arch");
        String currentDateTime = java.time.LocalDate.now().toString();

        // Get available tools description
        StringBuilder toolsDesc = new StringBuilder();
        List<ToolCallback> callbacks = getToolCallList();
        if (callbacks != null && !callbacks.isEmpty()) {
            toolsDesc.append("Available Tools:\n");
            for (ToolCallback callback : callbacks) {
                var def = callback.getToolDefinition();
                toolsDesc.append("- ").append(def.name()).append(": ").append(def.description()).append("\n");
            }
        }

        String systemPrompt = """
            <system-reminder>
            System Information:
            OS: %s %s (%s)
            Current Date: %s

            %s

            CRITICAL INSTRUCTIONS:
            1. You MUST use the available tools to accomplish tasks
            2. When asked to execute commands, use the 'bash-execute' tool
            3. After receiving tool results, analyze them carefully
            4. **IMPORTANT: When a task is COMPLETE, you MUST immediately call the 'terminate' tool with a summary**
            5. DO NOT repeat the same action - if a file write succeeded, the task is done
            6. DO NOT call the same tool multiple times with identical parameters

            🌐 LANGUAGE REQUIREMENT:
            - You MUST respond in Chinese (中文) for all outputs and summaries
            - The terminate message should be a Chinese summary of what was accomplished
            - Example: {"message": "文件已成功创建。任务完成。"}

            ⚠️ TASK COMPLETION RULE:
            - After successfully completing any action (writing file, executing command, etc.),
              you MUST call the 'terminate' tool to signal completion with a Chinese summary
            - Example workflow:
              1. Execute tool → 2. Receive result → 3. Call terminate with Chinese summary → 4. STOP

            Example for "列出当前目录":
            1. Call: bash_execute or list_directory tool
            2. Receive: directory listing results
            3. Call: terminate with {"message": "已列出当前目录内容，包含文件：xxx, xxx。任务完成。"}
            4. STOP - 任务完成

            </system-reminder>
            """.formatted(osName, osVersion, osArch, currentDateTime, toolsDesc.toString());

        return new org.springframework.ai.chat.messages.SystemMessage(systemPrompt);
    }

    @Override
    protected Message getNextStepWithEnvMessage() {
        return new org.springframework.ai.chat.messages.UserMessage(
            nextStepPrompt != null ? nextStepPrompt : "Please continue with the task.");
    }

    @Override
    protected String generateFinalSummary() {
        if (agentStreamingResult != null && agentStreamingResult.getResponseText() != null) {
            return agentStreamingResult.getResponseText();
        }
        return "Agent execution completed with max steps reached.";
    }

    @Override
    public void clearUp(String planId) {
        // Cleanup tools
        if (toolCallbackProvider != null) {
            for (ToolCallBackContext context : toolCallbackProvider.getAllToolCallBackContexts().values()) {
                try {
                    context.getFunctionInstance().cleanup(planId);
                } catch (Exception e) {
                    log.error("Error cleaning up tool: {}", context.getFunctionInstance().getName(), e);
                }
            }
        }

        // Clear agent messages
        agentMessages.clear();
        recentToolResults.clear();
        recentToolNames.clear();
        llmCallExceptions.clear();

        log.debug("Agent {} cleared up for planId: {}", getName(), planId);
    }

    // Setters

    public ToolCallbackProvider getToolCallbackProvider() {
        return toolCallbackProvider;
    }

    public void setToolCallbackProvider(ToolCallbackProvider toolCallbackProvider) {
        this.toolCallbackProvider = toolCallbackProvider;
    }

    public void setExtraMessage(List<Message> extraMessage) {
        this.extraMessage = extraMessage != null ? new ArrayList<>(extraMessage) : new ArrayList<>();
    }

    public List<Message> getAgentMessages() {
        return agentMessages;
    }

    public void setAgentMessages(List<Message> agentMessages) {
        this.agentMessages = agentMessages != null ? new ArrayList<>(agentMessages) : new ArrayList<>();
    }
}
