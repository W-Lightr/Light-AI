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
import cn.lightr.ai.agent.tool.SystemErrorReportTool;
import cn.lightr.ai.agent.tool.TerminateTool;
import cn.lightr.ai.agent.tool.ToolCallBackContext;
import cn.lightr.ai.agent.tool.ToolExecuteResult;
import cn.lightr.ai.core.client.LightAIClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.tool.ToolCallback;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Abstract base agent (JManus-aligned)
 * Provides the core framework for agent execution
 *
 * @author Lightr
 */
public abstract class BaseAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(BaseAgent.class);

    /**
     * Agent unique ID
     */
    protected final String id;

    /**
     * Agent name
     */
    protected final String name;

    /**
     * Agent description
     */
    protected final String description;

    /**
     * Agent properties
     */
    protected final AgentProperties properties;

    /**
     * AI client
     */
    protected final LightAIClient aiClient;

    /**
     * Provider ID
     */
    protected final String providerId;

    /**
     * Object mapper for JSON processing
     */
    protected ObjectMapper objectMapper;

    /**
     * Current plan ID
     */
    protected String currentPlanId;

    /**
     * Root plan ID
     */
    protected String rootPlanId;

    /**
     * Plan depth (for nested plans)
     */
    protected int planDepth;

    /**
     * Conversation ID
     */
    protected String conversationId;

    /**
     * Current step number
     */
    protected int currentStep = 0;

    /**
     * Agent state
     */
    protected AgentState state = AgentState.IDLE;

    /**
     * Constructor
     *
     * @param name Agent name
     * @param description Agent description
     * @param properties Agent properties
     * @param aiClient AI client
     * @param providerId Provider ID
     */
    protected BaseAgent(String name, String description, AgentProperties properties,
                        LightAIClient aiClient, String providerId) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.description = description;
        this.properties = properties;
        this.aiClient = aiClient;
        this.providerId = providerId;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public AgentState getState() {
        return state;
    }

    /**
     * Reset agent state and clear conversation history
     * Call this when starting a NEW conversation session (not each run within same session)
     */
    public abstract void reset();

    /**
     * Run the agent (keeps conversation history within same session)
     *
     * @return Execution result
     */
    public CompletableFuture<AgentExecResult> run() {
        currentStep = 0;
        state = AgentState.RUNNING;
        List<AgentExecResult> results = new ArrayList<>();

        return runStepRecursive(1, results)
            .exceptionally(e -> handleExceptionWithSystemErrorReport(e, results))
            .thenApply(finalResult -> {
                state = finalResult.getState();
                log.info("Agent {} execution completed with state: {}", name, state);
                return finalResult;
            });
    }

    /**
     * Run the agent with execution recording
     *
     * @param agentRequest Agent request/task
     * @return Execution result
     */
    public CompletableFuture<AgentExecResult> runWithRecording(String agentRequest) {
        // Initialize execution record
        initializeExecutionRecord(agentRequest);

        return run()
            .thenApply(result -> {
                // Complete execution record
                String errorMessage = result.getState() == AgentState.ERROR ? result.getResult() : null;
                completeExecutionRecord(result.getResult(), errorMessage);
                return result;
            });
    }

    /**
     * 初始化执行记录 (由具有记录器的子类覆盖)
     *
     * @param agentRequest Agent request
     */
    protected void initializeExecutionRecord(String agentRequest) {
        // Default: no recording
    }

    /**
     * 完整的执行记录 (被recorder的子类覆盖)
     *
     * @param result Execution result
     * @param errorMessage Error message
     */
    protected void completeExecutionRecord(String result, String errorMessage) {
        // Default: no recording
    }

    /**
     * Recursive step execution
     *
     * @param stepNum Current step number
     * @param results Accumulated results
     * @return CompletableFuture with execution result
     */
    protected CompletableFuture<AgentExecResult> runStepRecursive(int stepNum, List<AgentExecResult> results) {
        // Check max steps
        if (stepNum > properties.getMaxSteps()) {
            log.info("Agent {} reached max steps ({}), generating final summary", name, properties.getMaxSteps());
            String summary = generateFinalSummary();
            return terminateWithSummary(summary);
        }

        currentStep = stepNum;
        log.info("Agent {} executing step {}/{}", name, currentStep, properties.getMaxSteps());

        return step().thenCompose(stepResult -> {
            AgentState stepState = stepResult.getState();

            if (stepState == AgentState.FINISHED ||
                stepState == AgentState.INTERRUPTED ||
                stepState == AgentState.ERROR ||
                stepState == AgentState.BLOCKED) {

                String stateDesc = stepState.name();
                log.info("Agent {} execution {} at step {}/{}", name, stateDesc, currentStep, properties.getMaxSteps());
                results.add(stepResult);

                // Handle final processing
                handleCompletedExecution(stepState, results);

                return CompletableFuture.completedFuture(
                    new AgentExecResult(stepResult.getResult(), stepState, results));
            }

            results.add(stepResult);
            return runStepRecursive(stepNum + 1, results);
        });
    }

    /**
     * Execute a single step
     *
     * @return CompletableFuture with step result
     */
    protected abstract CompletableFuture<AgentExecResult> step();

    /**
     * Generate final summary when max steps reached
     *
     * @return Summary string
     */
    protected abstract String generateFinalSummary();

    /**
     * Handle exception by wrapping with SystemErrorReportTool
     *
     * @param exception Exception that occurred
     * @param results Accumulated results
     * @return AgentExecResult with error information
     */
    protected AgentExecResult handleExceptionWithSystemErrorReport(Throwable exception, List<AgentExecResult> results) {
        log.error("Agent {} execution failed with exception", name, exception);

        try {
            SystemErrorReportTool errorTool = new SystemErrorReportTool(currentPlanId, objectMapper);

            String functionName = "unknown";
            StackTraceElement[] stackTrace = exception.getStackTrace();
            if (stackTrace != null && stackTrace.length > 0) {
                for (StackTraceElement element : stackTrace) {
                    String methodName = element.getMethodName();
                    if (methodName.equals("act") || methodName.equals("step") || methodName.equals("runStepRecursive")) {
                        functionName = methodName + "()";
                        break;
                    }
                }
            }

            String errorMessage = String.format("System execution error at step %d: %s",
                currentStep, exception.getMessage());

            Map<String, Object> errorInput = new HashMap<>();
            errorInput.put("errorMessage", errorMessage);
            errorInput.put("functionName", functionName);
            errorInput.put("stepNumber", currentStep);
            errorInput.put("agentName", name);

            ToolExecuteResult toolResult = errorTool.run(errorInput);

            AgentExecResult errorResult = new AgentExecResult(toolResult.getOutput(), AgentState.ERROR);
            results.add(errorResult);
            return errorResult;

        } catch (Exception e) {
            log.error("Failed to handle exception with SystemErrorReportTool", e);
            String fallbackError = "System error: " + exception.getMessage();
            AgentExecResult fallbackResult = new AgentExecResult(fallbackError, AgentState.ERROR);
            results.add(fallbackResult);
            return fallbackResult;
        }
    }

    /**
     * Terminate agent execution with summary
     *
     * @param summary Summary string
     * @return CompletableFuture with termination result
     */
    protected CompletableFuture<AgentExecResult> terminateWithSummary(String summary) {
        try {
            log.info("Agent {} terminating with summary", name);

            TerminateTool terminateTool = new TerminateTool(currentPlanId, "message", objectMapper);

            Map<String, Object> terminationData = new HashMap<>();
            terminationData.put("message", "Agent execution terminated. Summary: " + summary);

            ToolExecuteResult result = terminateTool.run(terminationData);

            return CompletableFuture.completedFuture(
                new AgentExecResult(result.getOutput(), AgentState.FINISHED));

        } catch (Exception e) {
            log.error("Failed to terminate agent with summary", e);
            return CompletableFuture.completedFuture(
                new AgentExecResult("Terminate failed: " + e.getMessage(), AgentState.ERROR));
        }
    }

    /**
     * Handle completed execution based on final state
     *
     * @param finalState Final state
     * @param results Results list
     */
    protected void handleCompletedExecution(AgentState finalState, List<AgentExecResult> results) {
        log.info("Agent {} handling completed execution with state: {}", name, finalState);
        // Subclasses can override for additional handling
    }

    /**
     * Get think message (system prompt)
     *
     * @return System message
     */
    protected Message getThinkMessage() {
        String osName = System.getProperty("os.name");
        String osVersion = System.getProperty("os.version");
        String osArch = System.getProperty("os.arch");
        String currentDateTime = java.time.LocalDate.now().toString();

        boolean isDebugMode = properties.isDebugDetail();
        String detailOutput = "";
        if (isDebugMode) {
            detailOutput = """
                Important Notes:
                1. When using tool calls, you must provide explanations describing the reason for using this tool and the thinking behind it
                2. If the current step requirements have been completed, call the terminate tool to finish.
                """;
        } else {
            detailOutput = """
                Important Notes:
                1. If the current step requirements have been completed, call the terminate tool to finish.
                """;
        }

        Map<String, Object> variables = new HashMap<>();
        variables.put("osName", osName);
        variables.put("osVersion", osVersion);
        variables.put("osArch", osArch);
        variables.put("currentDateTime", currentDateTime);
        variables.put("detailOutput", detailOutput);

        String stepExecutionPrompt = """
            <system-reminder>
            System Information:
            OS: {osName} {osVersion} ({osArch})
            Current Date: {currentDateTime}

            {detailOutput}
            </system-reminder>
            """;

        PromptTemplate template = new PromptTemplate(stepExecutionPrompt);
        return template.createMessage(variables);
    }

    /**
     * Get next step environment message
     *
     * @return Environment message
     */
    protected abstract Message getNextStepWithEnvMessage();

    /**
     * Get tool call list
     *
     * @return List of tool callbacks
     */
    public abstract List<ToolCallback> getToolCallList();

    /**
     * Get tool callback context
     *
     * @param toolKey Tool key
     * @return Tool callback context
     */
    public abstract ToolCallBackContext getToolCallBackContext(String toolKey);

    // Getters and setters for plan IDs

    public String getCurrentPlanId() {
        return currentPlanId;
    }

    public void setCurrentPlanId(String planId) {
        this.currentPlanId = planId;
    }

    public String getRootPlanId() {
        return rootPlanId;
    }

    public void setRootPlanId(String rootPlanId) {
        this.rootPlanId = rootPlanId;
    }

    public int getPlanDepth() {
        return planDepth;
    }

    public void setPlanDepth(int planDepth) {
        this.planDepth = planDepth;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public AgentProperties getProperties() {
        return properties;
    }
}
