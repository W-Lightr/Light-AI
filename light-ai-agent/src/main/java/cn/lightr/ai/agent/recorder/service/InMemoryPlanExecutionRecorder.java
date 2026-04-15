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
package cn.lightr.ai.agent.recorder.service;

import cn.lightr.ai.agent.core.AgentState;
import cn.lightr.ai.agent.recorder.entity.*;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;

/**
 * In-Memory Plan Execution Recorder Implementation
 * Default implementation - automatically disabled when custom implementation is provided
 * (registered via AgentAutoConfiguration with @ConditionalOnMissingBean)
 *
 * To use custom database storage, implement PlanExecutionRecorder interface
 * and register it as a Spring Bean. This implementation will be automatically disabled.
 *
 * @author Lightr
 */
@Slf4j
public class InMemoryPlanExecutionRecorder implements PlanExecutionRecorder {

    /**
     * Plan execution records storage
     * Key: planId, Value: PlanExecutionRecord
     */
    private final Map<String, PlanExecutionRecord> planRecords = new ConcurrentHashMap<>();

    /**
     * Agent execution records storage
     * Key: agentId, Value: AgentExecutionRecord
     */
    private final Map<String, AgentExecutionRecord> agentRecords = new ConcurrentHashMap<>();

    /**
     * ThinkAct records storage
     * Key: thinkActId, Value: ThinkActRecord
     */
    private final Map<String, ThinkActRecord> thinkActRecords = new ConcurrentHashMap<>();

    /**
     * Plan to agents mapping
     * Key: planId, Value: List of agentIds
     */
    private final Map<String, List<String>> planAgentMapping = new ConcurrentHashMap<>();

    /**
     * Agent to ThinkAct mapping
     * Key: agentId, Value: List of thinkActIds
     */
    private final Map<String, List<String>> agentThinkActMapping = new ConcurrentHashMap<>();

    @Override
    public PlanExecutionRecord recordPlanExecutionStart(String planId, String title, String userRequest) {
        if (planId == null) {
            planId = UUID.randomUUID().toString();
        }

        PlanExecutionRecord record = new PlanExecutionRecord(planId);
        record.startExecution(title, userRequest);
        planRecords.put(planId, record);
        planAgentMapping.put(planId, new ArrayList<>());

        log.info("Recorded plan execution start: planId={}, title={}", planId, title);
        return record;
    }

    @Override
    public void recordPlanCompletion(String planId, String summary) {
        PlanExecutionRecord record = planRecords.get(planId);
        if (record == null) {
            log.warn("Plan record not found for completion: planId={}", planId);
            return;
        }

        record.completeExecution(summary);
        log.info("Recorded plan completion: planId={}, completed={}", planId, record.isCompleted());
    }

    @Override
    public AgentExecutionRecord recordAgentExecutionStart(String planId, String agentId, String agentName,
                                                           String agentDescription, String agentRequest, int maxSteps) {
        if (agentId == null) {
            agentId = UUID.randomUUID().toString();
        }

        AgentExecutionRecord record = new AgentExecutionRecord(agentId, agentName, agentDescription);
        record.startExecution(agentRequest, maxSteps);
        agentRecords.put(agentId, record);
        agentThinkActMapping.put(agentId, new ArrayList<>());

        // Link agent to plan
        PlanExecutionRecord planRecord = planRecords.get(planId);
        if (planRecord != null) {
            planRecord.addAgentExecutionRecord(record);
            List<String> agentIds = planAgentMapping.get(planId);
            if (agentIds != null) {
                agentIds.add(agentId);
            }
        }

        log.info("Recorded agent execution start: agentId={}, agentName={}, maxSteps={}",
            agentId, agentName, maxSteps);
        return record;
    }

    @Override
    public void recordAgentExecutionCompletion(String planId, String agentId, String result, String errorMessage) {
        AgentExecutionRecord record = agentRecords.get(agentId);
        if (record == null) {
            log.warn("Agent record not found for completion: agentId={}", agentId);
            return;
        }

        if (errorMessage != null && !errorMessage.isEmpty()) {
            record.completeExecutionWithError(errorMessage, result);
        } else {
            record.completeExecution(result);
        }

        log.info("Recorded agent execution completion: agentId={}, status={}", agentId, record.getStatus());
    }

    @Override
    public ThinkActRecord recordThinkingStart(String planId, String agentId, String thinkInput,
                                               int stepNumber, int roundNumber) {
        String thinkActId = "ta-" + System.currentTimeMillis() + "-" + (int)(Math.random() * 10000);

        ThinkActRecord record = new ThinkActRecord(thinkActId, stepNumber, roundNumber);
        record.startThinking(thinkInput);
        thinkActRecords.put(thinkActId, record);

        // Link ThinkAct to agent
        AgentExecutionRecord agentRecord = agentRecords.get(agentId);
        if (agentRecord != null) {
            agentRecord.addThinkActStep(record);
            List<String> thinkActIds = agentThinkActMapping.get(agentId);
            if (thinkActIds != null) {
                thinkActIds.add(thinkActId);
            }
        }

        log.debug("Recorded thinking start: thinkActId={}, stepNumber={}, roundNumber={}",
            thinkActId, stepNumber, roundNumber);
        return record;
    }

    @Override
    public void recordThinkingCompletion(String planId, String thinkActId, String thinkOutput,
                                          boolean hasToolCalls, Integer inputTokenCount, Integer outputTokenCount,
                                          String modelName) {
        ThinkActRecord record = thinkActRecords.get(thinkActId);
        if (record == null) {
            log.warn("ThinkAct record not found for completion: thinkActId={}", thinkActId);
            return;
        }

        record.finishThinking(thinkOutput, hasToolCalls);
        record.setInputTokenCount(inputTokenCount);
        record.setOutputTokenCount(outputTokenCount);
        record.setModelName(modelName);

        log.debug("Recorded thinking completion: thinkActId={}, hasToolCalls={}, tokens={}",
            thinkActId, hasToolCalls, inputTokenCount + "+" + outputTokenCount);
    }

    @Override
    public void recordActionStart(String planId, String thinkActId) {
        ThinkActRecord record = thinkActRecords.get(thinkActId);
        if (record == null) {
            log.warn("ThinkAct record not found for action start: thinkActId={}", thinkActId);
            return;
        }

        record.startAction();
        log.debug("Recorded action start: thinkActId={}", thinkActId);
    }

    @Override
    public void recordToolCall(String planId, String thinkActId, ActToolInfo toolInfo) {
        ThinkActRecord record = thinkActRecords.get(thinkActId);
        if (record == null) {
            log.warn("ThinkAct record not found for tool call: thinkActId={}", thinkActId);
            return;
        }

        toolInfo.setStartTime(System.currentTimeMillis());
        record.addToolCall(toolInfo);

        log.debug("Recorded tool call: thinkActId={}, toolName={}, toolCallId={}",
            thinkActId, toolInfo.getName(), toolInfo.getToolCallId());
    }

    @Override
    public void recordToolResult(String planId, String toolCallId, String result) {
        // Find the ThinkActRecord containing this tool call
        for (ThinkActRecord record : thinkActRecords.values()) {
            if (record.getActToolInfoList() != null) {
                for (ActToolInfo toolInfo : record.getActToolInfoList()) {
                    if (toolInfo.getToolCallId() != null && toolInfo.getToolCallId().equals(toolCallId)) {
                        toolInfo.setEndTime(System.currentTimeMillis());
                        toolInfo.setResult(result);
                        log.debug("Recorded tool result: toolCallId={}, resultLength={}",
                            toolCallId, result != null ? result.length() : 0);
                        return;
                    }
                }
            }
        }

        log.warn("Tool call not found for result: toolCallId={}", toolCallId);
    }

    @Override
    public void recordActionCompletion(String planId, String thinkActId, String actionResult,
                                         AgentState status) {
        ThinkActRecord record = thinkActRecords.get(thinkActId);
        if (record == null) {
            log.warn("ThinkAct record not found for action completion: thinkActId={}", thinkActId);
            return;
        }

        ExecutionStatus execStatus = convertAgentStateToExecutionStatus(status);
        record.finishAction(actionResult, execStatus);

        log.debug("Recorded action completion: thinkActId={}, status={}", thinkActId, execStatus);
    }

    @Override
    public PlanExecutionRecord getPlanExecutionRecord(String planId) {
        return planRecords.get(planId);
    }

    @Override
    public AgentExecutionRecord getAgentExecutionRecord(String planId, String agentId) {
        return agentRecords.get(agentId);
    }

    @Override
    public List<PlanExecutionRecord> getAllPlanExecutionRecords() {
        return new ArrayList<>(planRecords.values());
    }

    @Override
    public void clearExecutionRecord(String planId) {
        // Clear ThinkAct records for agents in this plan
        List<String> agentIds = planAgentMapping.get(planId);
        if (agentIds != null) {
            for (String agentId : agentIds) {
                List<String> thinkActIds = agentThinkActMapping.get(agentId);
                if (thinkActIds != null) {
                    for (String thinkActId : thinkActIds) {
                        thinkActRecords.remove(thinkActId);
                    }
                    agentThinkActMapping.remove(agentId);
                }
                agentRecords.remove(agentId);
            }
            planAgentMapping.remove(planId);
        }

        // Clear plan record
        planRecords.remove(planId);

        log.info("Cleared execution records for plan: planId={}", planId);
    }

    @Override
    public void clearAllExecutionRecords() {
        planRecords.clear();
        agentRecords.clear();
        thinkActRecords.clear();
        planAgentMapping.clear();
        agentThinkActMapping.clear();

        log.info("Cleared all execution records");
    }

    /**
     * Convert AgentState to ExecutionStatus
     *
     * @param agentState Agent state
     * @return Execution status
     */
    private ExecutionStatus convertAgentStateToExecutionStatus(AgentState agentState) {
        if (agentState == null) {
            return ExecutionStatus.IDLE;
        }

        switch (agentState) {
            case IDLE:
                return ExecutionStatus.IDLE;
            case RUNNING:
                return ExecutionStatus.RUNNING;
            case FINISHED:
            case INTERRUPTED:
            case ERROR:
            case BLOCKED:
                return ExecutionStatus.FINISHED;
            default:
                return ExecutionStatus.IDLE;
        }
    }

}