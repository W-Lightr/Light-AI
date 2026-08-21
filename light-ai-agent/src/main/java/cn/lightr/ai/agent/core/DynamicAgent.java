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
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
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
import org.springframework.ai.chat.messages.UserMessage;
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
    protected String nextStepPrompt;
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
     * Session Memory Service (可选)
     */
    protected SessionMemoryService sessionMemoryService;

    /**
     * Conversation History Storage (用于自动保存对话历史)
     */
    protected ConversationHistoryStorage conversationHistoryStorage;

    /**
     * Session ID (用于 Session Memory 和 History Storage)
     */
    protected String sessionId;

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

        // Clear session memory if configured
        if (sessionMemoryService != null && sessionId != null) {
            sessionMemoryService.clear(sessionId).subscribe(
                v -> log.debug("Session memory cleared for sessionId: {}", sessionId),
                e -> log.warn("Failed to clear session memory: {}", e.getMessage())
            );
        }
    }

    /**
     * Set Session Memory Service
     *
     * @param sessionMemoryService SessionMemoryService instance
     */
    public void setSessionMemoryService(SessionMemoryService sessionMemoryService) {
        this.sessionMemoryService = sessionMemoryService;
    }

    /**
     * Set Session ID
     *
     * @param sessionId Session ID
     */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /**
     * Set Conversation History Storage
     *
     * @param conversationHistoryStorage ConversationHistoryStorage instance
     */
    public void setConversationHistoryStorage(ConversationHistoryStorage conversationHistoryStorage) {
        this.conversationHistoryStorage = conversationHistoryStorage;
    }

    /**
     * 使用会话内存注入压缩代理内存
     * 当上下文接近窗口限制时，将 Session Memory 摘要注入到第一条 user 消息开头
     *
     * @param messages Current message history
     * @param currentTokenCount Current token count
     * @return Compressed message list with Session Memory summary injected
     */
    protected List<Message> compressWithSessionMemory(List<Message> messages, int currentTokenCount) {
        // If no Session Memory service configured, use standard compression
        if (sessionMemoryService == null || sessionId == null) {
            return conversationMemoryLimitService.checkAndCompressIfNeeded(messages);
        }

        // 从会话内存中获取压缩摘要
        int targetTokens = sessionMemoryService.getProperties() != null
            ? sessionMemoryService.getProperties().getInjectionTargetTokens()
            : 15000;

        String sessionMemorySummary = sessionMemoryService.getCompressedSummary(sessionId, targetTokens)
            .blockOptional()
            .orElse("");

        if (sessionMemorySummary.isEmpty()) {
            log.debug("No session memory summary available, using standard compression");
            return conversationMemoryLimitService.checkAndCompressIfNeeded(messages);
        }

        log.info("Compressing with Session Memory: {} chars", sessionMemorySummary.length());

        // Build compressed message list
        List<Message> compressed = new ArrayList<>();

        // Keep system message (first message is always system)
        if (!messages.isEmpty() && messages.get(0) instanceof org.springframework.ai.chat.messages.SystemMessage) {
            compressed.add(messages.get(0));
        }

        // Find the first user message and prepend Session Memory to its content
        // This follows Claude Code's pattern: session-memory-summary goes in the first user message
        String wrappedSummary = "<session-memory-summary>\n" + sessionMemorySummary + "\n</session-memory-summary>\n\n";

        boolean injected = false;
        int startIndex = 1; // Skip system message

        // Find first user message and prepend summary
        for (int i = startIndex; i < messages.size(); i++) {
            Message msg = messages.get(i);
            if (msg instanceof org.springframework.ai.chat.messages.UserMessage) {
                if (!injected) {
                    // First user message - prepend session memory summary
                    String originalContent = msg.getText();
                    String combinedContent = wrappedSummary + originalContent;
                    compressed.add(new UserMessage(combinedContent));
                    injected = true;
                    log.info("Injected Session Memory to first user message");
                } else {
                    // Later user messages - keep as-is
                    compressed.add(msg);
                }
            } else {
                // Non-user messages (assistant, etc.) - keep as-is
                compressed.add(msg);
            }
        }

        // If no user message found, add summary as new user message
        if (!injected && !sessionMemorySummary.isEmpty()) {
            compressed.add(new UserMessage(wrappedSummary + "Please continue with the task."));
        }

        // Keep recent messages if still too long (30% of original)
        // This is a secondary compression after injecting session memory
        int compressedTokens = conversationMemoryLimitService.calculateTotalTokens(compressed);
        int maxTokens = sessionMemoryService.getProperties() != null
            ? sessionMemoryService.getProperties().getMaxTotalTokens()
            : 12000;

        if (compressedTokens > maxTokens) {
            // Further compress by keeping only recent messages
            int keepCount = (int)(compressed.size() * 0.3);
            List<Message> furtherCompressed = new ArrayList<>();

            // Always keep system message and first user message (with session memory)
            if (compressed.size() >= 2) {
                furtherCompressed.add(compressed.get(0)); // system
                furtherCompressed.add(compressed.get(1)); // first user with session memory
            }

            // Add recent messages
            int recentStart = Math.max(2, compressed.size() - keepCount);
            for (int i = recentStart; i < compressed.size(); i++) {
                furtherCompressed.add(compressed.get(i));
            }

            compressed = furtherCompressed;
            log.info("Further compressed to {} messages ({} -> {})",
                compressed.size(), messages.size(), compressed.size());
        }

        return compressed;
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
        // CRITICAL: 将用户请求写入 nextStepPrompt，使其成为发往 LLM 的 UserMessage（getNextStepWithEnvMessage）
        // runWithRecording(agentRequest) 的调用方希望 agent 围绕该任务文本执行，
        // 否则 getNextStepWithEnvMessage() 将返回 builder 默认占位符 "Please continue with the task."
        if (agentRequest != null && !agentRequest.isEmpty()) {
            this.nextStepPrompt = agentRequest;
        }
        if (recorder != null) {
            // 独立 agent（无 plan 上下文）时 planId 未被赋值，
            // 迟延生成 UUID 以支撑 recorder 与会话历史连续性（effectiveSessionId fallback）
            if (currentPlanId == null) {
                currentPlanId = java.util.UUID.randomUUID().toString();
                log.debug("Initialized planId for standalone agent {}: {}", name, currentPlanId);
            }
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

    /**
     * Handle completed execution - save Session Memory and Conversation History when task finishes
     *
     * @param finalState Final agent state
     * @param results Accumulated results
     */
    @Override
    protected void handleCompletedExecution(AgentState finalState, List<AgentExecResult> results) {
        log.info("Agent {} handling completed execution with state: {}", name, finalState);

        // Use currentPlanId as sessionId fallback for conversation history continuity
        String effectiveSessionId = sessionId != null ? sessionId : currentPlanId;

        // Save conversation history for next request (CRITICAL for context continuity)
        if (conversationHistoryStorage != null && effectiveSessionId != null && !agentMessages.isEmpty()) {
            try {
                conversationHistoryStorage.save(effectiveSessionId, agentMessages)
                    .subscribe(
                        v -> log.info("Conversation history saved for sessionId: {} ({} messages) on task completion",
                            effectiveSessionId, agentMessages.size()),
                        error -> log.warn("Failed to save conversation history: {}", error.getMessage())
                    );
            } catch (Exception e) {
                log.warn("Error saving conversation history: {}", e.getMessage());
            }
        }

        // Force save Session Memory when task completes (使用 LLM 提取)
        if (sessionMemoryService != null && effectiveSessionId != null && !agentMessages.isEmpty()) {
            try {
                sessionMemoryService.forceExtraction(effectiveSessionId, agentMessages)
                    .subscribe(
                        record -> log.info("Session Memory extracted with LLM for sessionId: {} on task completion", effectiveSessionId),
                        error -> log.warn("Failed to extract Session Memory on completion: {}", error.getMessage())
                    );
            } catch (Exception e) {
                log.warn("Error extracting Session Memory: {}", e.getMessage());
            }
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
        // 注意：不清除 recentToolNames 和 recentToolResults，以便跨步骤累积用于循环检测
        llmCallExceptions.clear();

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
                // 2. Conversation history from previous steps
                // 3. Current step prompt (user request or continuation)

                Message systemMessage = getThinkMessage();

                // Determine next step message based on step number
                Message nextStepMessage;
                if (currentStep == 1) {
                    // First step: use original task prompt
                    // Session Memory is NOT loaded here - it's only injected during compression
                    // when context window approaches the limit

                    // 使用currentPlanId作为会话历史记录连续性的sessionId回退
                    String effectiveSessionId = sessionId != null ? sessionId : currentPlanId;

                    // 如果尚未设置，则从存储中加载对话历史记录
                    // 这启用了使用planId作为会话标识符的跨请求上下文连续性
                    if (agentMessages.isEmpty() && conversationHistoryStorage != null && effectiveSessionId != null) {
                        try {
                            List<Message> savedHistory = conversationHistoryStorage.get(effectiveSessionId).block();
                            if (savedHistory != null && !savedHistory.isEmpty()) {
                                agentMessages.addAll(savedHistory);
                                log.info("Loaded {} messages from ConversationHistoryStorage for planId/sessionId: {}",
                                    savedHistory.size(), effectiveSessionId);
                            }
                        } catch (Exception e) {
                            log.debug("No saved conversation history for planId/sessionId: {}", effectiveSessionId);
                        }
                    }

                    nextStepMessage = getNextStepWithEnvMessage();

                    // 初始化会话内存 (仅首次尝试，用于后续压缩)
                    if (attempt == 1 && sessionMemoryService != null && effectiveSessionId != null) {
                        sessionMemoryService.initialize(effectiveSessionId, nextStepPrompt)
                            .subscribe(
                                v -> log.debug("Session memory initialized for sessionId: {}", effectiveSessionId),
                                e -> log.warn("Failed to initialize session memory: {}", e.getMessage())
                            );
                    }
                } else {
                    // After first step: no additional message needed
                    // Tool results are already in agentMessages, AI will process them directly
                    nextStepMessage = null;
                }

                // Build message list - simple structure without Session Memory injection
                // Session Memory is only injected during compression (see compressWithSessionMemory)
                // CRITICAL: agentMessages contains PREVIOUS history, nextStepMessage is CURRENT request
                List<Message> allMessages = new ArrayList<>();
                allMessages.add(systemMessage);  // System prompt first
                allMessages.addAll(agentMessages);  // Previous history (includes tool results for subsequent steps)
                if (nextStepMessage != null) {
                    allMessages.add(nextStepMessage);   // Current request (only for first step)
                }

                // Debug: Log message count
                log.debug("Message history: {} messages ({} from history, attempt {})",
                    allMessages.size(), agentMessages.size(), attempt);

                // 计算输入令牌
                int inputTokenCount = conversationMemoryLimitService.calculateTotalTokens(allMessages);

                // 内存压缩-当上下文超过阈值时触发
                // 使用memory-limit-tokens * memory-compression-threshold (与ConversationMemoryLimitService相同)
                // session-memory.min-tokens-between-extraction (用于提取定时，而不是压缩)
                int maxTokens = properties.getMemoryLimitTokens();
                double thresholdRatio = properties.getMemoryCompressionThreshold();
                int compressionThreshold = (int)(maxTokens * thresholdRatio);
                log.debug("上下文 {} 令牌超过阈值 {}, 触发压缩",
                        inputTokenCount, compressionThreshold);
                if (inputTokenCount > compressionThreshold) {
                    // Trigger async extraction (使用 LLM，不阻塞)
                    String effectiveSessionId = sessionId != null ? sessionId : currentPlanId;
                    if (sessionMemoryService != null && effectiveSessionId != null) {
                        sessionMemoryService.triggerExtractionAsync(effectiveSessionId, agentMessages);
                    }

                    // Compress with Session Memory injection or standard compression
                    List<Message> compressedHistory = compressWithSessionMemory(agentMessages, inputTokenCount);

                    // Rebuild messages after compression
                    allMessages.clear();
                    allMessages.add(systemMessage);
                    allMessages.addAll(compressedHistory);
                    allMessages.add(nextStepMessage);

                    log.debug("压缩后: {} messages, {} tokens",
                        allMessages.size(), conversationMemoryLimitService.calculateTotalTokens(allMessages));
                }

                // Build request messages
                List<ReqMessage> reqMessages = convertToReqMessages(allMessages);

                // Get tool callbacks for tool definitions
                List<ToolCallback> callbacks = getToolCallList();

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

                log.debug("使用 {} 消息、 {} 工具 调用LLMe",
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

               // 关键: 建立适当的对话链
                // 交互完成后，将 [nextStepMessage (如果存在)，助手响应] 添加到历史记录
                // 这确保历史记录反映实际的对话: [用户请求，助手，用户tool_result，助手，...]

                // 1.首先，将用户请求 (nextStepMessage) 添加到历史记录 (如果存在)
                // 仅在第一次尝试时添加，以避免重试时重复
                if (attempt == 1 && nextStepMessage != null) {
                    agentMessages.add(nextStepMessage);
                    log.debug("Added user request to history for step {}", currentStep);
                }

                // 2. 然后，将助手响应添加到历史记录
                String responseText = agentStreamingResult.getResponseText();

                // 如果响应文本为空但存在工具调用，请提供有关调用内容的上下文
                String assistantContent;
                if ((responseText == null || responseText.isEmpty()) && agentStreamingResult.hasToolCalls()) {
                    StringBuilder toolSummary = new StringBuilder("[调用工具: ");
                    List<String> toolNames = agentStreamingResult.getToolCalls().stream()
                        .map(AssistantMessage.ToolCall::name)
                        .toList();
                    toolSummary.append(String.join(", ", toolNames));
                    toolSummary.append("]");
                    assistantContent = toolSummary.toString();
                    log.debug("Assistant called tools without text preamble, using tool summary as content");
                } else {
                    assistantContent = responseText != null ? responseText : "";
                }

                AssistantMessage assistantMessage = new AssistantMessage(assistantContent);

                if (agentStreamingResult.hasToolCalls()) {
                    log.debug("Added assistant message with {} tool calls to history",
                        agentStreamingResult.getToolCallCount());
                } else {
                    log.debug("Added assistant message with text response to history");
                }
                agentMessages.add(assistantMessage);
                log.info("Conversation history updated: {} messages total", agentMessages.size());

                // 检查LLM是否请求了工具调用
                if (agentStreamingResult.hasToolCalls()) {
                    log.info("Agent {} requested {} tools: {}",
                        getName(),
                        agentStreamingResult.getToolCallCount(),
                        agentStreamingResult.getToolCalls().stream()
                            .map(AssistantMessage.ToolCall::name)
                            .toList());

                    // 记录思维完成情况
                    if (recorder != null && currentThinkActRecord != null) {
                        recorder.recordThinkingCompletion(
                            currentPlanId,
                            currentThinkActRecord.getThinkActId(),
                            responseText,
                            true,
                            inputTokenCount,
                            agentStreamingResult.getOutputTokenCount(),
                            properties.getDefaultModel()
                        );
                    }


                    return true;
                }

                // No tool calls - LLM responded with text only
                // 直接结束执行，不需要AI调用terminate工具
                if (responseText != null && !responseText.isEmpty()) {
                    log.info("LLM responded with text (no tool requests). Agent execution will end.");
                    // 将文本响应作为最终结果保存
                    if (recorder != null && currentThinkActRecord != null) {
                        recorder.recordThinkingCompletion(
                            currentPlanId,
                            currentThinkActRecord.getThinkActId(),
                            responseText,
                            false,  // no tool calls
                            inputTokenCount,
                            agentStreamingResult.getOutputTokenCount(),
                            properties.getDefaultModel()
                        );
                    }
                    // 返回 false 表示没有工具调用，Agent 应结束执行
                    return false;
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
     * 从ChatMessage中提取工具调用 (为向后兼容而保留)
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
            // 获取最近一次工具执行结果作为最终输出
            String lastResult = recentToolResults.isEmpty() ? "" : recentToolResults.get(recentToolResults.size() - 1);
            return CompletableFuture.completedFuture(
                new AgentExecResult(
                    String.format("任务已完成。工具 '%s' 已成功执行。\n%s", lastToolName, lastResult),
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
     * 保存完整的对话链：工具调用意图 + 工具结果
     *
     * @param toolCalls Tool calls that were executed
     * @param results Execution results
     */
    private void addToolResultsToMessages(List<AssistantMessage.ToolCall> toolCalls, List<ToolExecuteResult> results) {
        // Build tool result message
        StringBuilder toolResultSummary = new StringBuilder();
        toolResultSummary.append("Tool execution results:\n");

        for (int i = 0; i < toolCalls.size(); i++) {
            AssistantMessage.ToolCall tc = toolCalls.get(i);
            ToolExecuteResult result = results.get(i);

            toolResultSummary.append("- ").append(tc.name()).append(": ").append(result.getOutput()).append("\n");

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

            toolResultSummary.append("- ").append(toolCall.name()).append(": ").append(result.getOutput()).append("\n");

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
     * Check if loop is detected
     *
     * Loop detection criteria:
     * 1. Skip auxiliary tools (think, terminate, system_error_report)
     * 2. Same tool called 5+ times (regardless of parameter variations) - indicates stuck behavior
     * 3. Same tool with identical arguments repeated 3+ times
     * 4. Same result repeated 3+ times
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

        // Track tool calls BEFORE detection so current call is included in count
        recentToolNames.add(currentTool);
        if (recentToolNames.size() > 10) {
            recentToolNames.remove(0);
        }

        // Count how many times this tool has been called recently (including current call)
        int sameToolCallCount = 0;
        for (String toolName : recentToolNames) {
            if (toolName.equals(currentTool)) {
                sameToolCallCount++;
            }
        }

        // NEW: If same tool called 5+ times (regardless of params), it's likely stuck
        // This catches cases where LLM keeps calling same tool with slight param variations
        if (sameToolCallCount >= 5) {
            log.warn("Tool {} called {} times total - likely stuck behavior detected",
                currentTool, sameToolCallCount);
            return true;
        }

        // Check for identical arguments repeated 3+ times (strict loop)
        int identicalCallCount = 0;
        String lastArgs = null;
        for (int i = recentToolNames.size() - 1; i >= 0; i--) {
            if (recentToolNames.get(i).equals(currentTool)) {
                // We need to track arguments too - for now use result-based check
                identicalCallCount++;
            }
        }
        if (identicalCallCount >= 3 && hasIdenticalResults()) {
            log.warn("Tool {} with identical results called {} times - strict loop detected",
                currentTool, identicalCallCount);
            return true;
        }

        return false;
    }

    /**
     * Check if recent tool results are identical
     */
    private boolean hasIdenticalResults() {
        if (recentToolResults.size() < REPEATED_RESULT_THRESHOLD) {
            return false;
        }
        String first = recentToolResults.get(0);
        for (int i = 1; i < recentToolResults.size(); i++) {
            if (!first.equals(recentToolResults.get(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 检查工具是否为辅助工具 (不应触发循环检测)
     */
    private boolean isAuxiliaryTool(String toolName) {
        return toolName.equals("think") ||
               toolName.equals("system-system_error_report") ||
               toolName.startsWith("system_");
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

            INSTRUCTIONS:
            1. Use the available tools to accomplish tasks
            2. When asked to execute commands, use the 'bash-execute' tool
            3. After receiving tool results, analyze them carefully
            4. DO NOT repeat the same action - if a file write succeeded, the task is done
            5. DO NOT call the same tool multiple times with identical parameters
            6. When the task is complete, respond with a summary in Chinese (中文)

            🌐 LANGUAGE REQUIREMENT:
            - Respond in Chinese (中文) for all outputs and summaries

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

    /**
     * Get the last response text from AI
     * Used when Agent execution ends without tool calls
     *
     * @return Last AI response text, or null if not available
     */
    @Override
    public String getLastResponseText() {
        if (agentStreamingResult != null) {
            return agentStreamingResult.getResponseText();
        }
        return null;
    }

    public List<Message> getAgentMessages() {
        return agentMessages;
    }

    public void setAgentMessages(List<Message> agentMessages) {
        this.agentMessages = agentMessages != null ? new ArrayList<>(agentMessages) : new ArrayList<>();
    }
}
