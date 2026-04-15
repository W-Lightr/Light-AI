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
package cn.lightr.ai.agent.recorder.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plan Execution Record
 * 记录有关计划执行流程的详细信息
 *
 * Data structure:
 * 1. 基本信息-planId，title，userRequest
 * 2. 执行流程-agentExecutionRecords (AgentExecutionRecord列表)
 * 3. 执行结果-已完成，汇总
 *
 * @author Lightr
 */
@Data
public class PlanExecutionRecord {

    /**
     * Unique identifier for this plan
     */
    private String planId;

    /**
     * Plan title
     */
    private String title;

    /**
     * User's original request
     */
    private String userRequest;

    /**
     * Execution start time (milliseconds)
     */
    private Long startTime;

    /**
     * Execution end time (milliseconds)
     */
    private Long endTime;

    /**
     * Whether execution is completed
     */
    private boolean completed;

    /**
     * Execution summary
     */
    private String summary;

    /**
     * Current step index being executed
     */
    private int currentStepIndex;

    /**
     * List of agent execution records
     */
    private List<AgentExecutionRecord> agentExecutionRecords;

    /**
     * Model name used
     */
    private String modelName;

    /**
     * Total input tokens across all agents
     */
    private Integer totalInputTokens;

    /**
     * Total output tokens across all agents
     */
    private Integer totalOutputTokens;

    /**
     * Default constructor
     */
    public PlanExecutionRecord() {
        this.startTime = System.currentTimeMillis();
        this.completed = false;
        this.agentExecutionRecords = new ArrayList<>();
        this.currentStepIndex = 0;
    }

    /**
     * Constructor with planId
     *
     * @param planId Unique plan identifier
     */
    public PlanExecutionRecord(String planId) {
        this.planId = planId;
        this.startTime = System.currentTimeMillis();
        this.completed = false;
        this.agentExecutionRecords = new ArrayList<>();
        this.currentStepIndex = 0;
    }

    /**
     * Constructor with planId and userRequest
     *
     * @param planId Unique plan identifier
     * @param userRequest User's original request
     */
    public PlanExecutionRecord(String planId, String userRequest) {
        this.planId = planId;
        this.userRequest = userRequest;
        this.startTime = System.currentTimeMillis();
        this.completed = false;
        this.agentExecutionRecords = new ArrayList<>();
        this.currentStepIndex = 0;
    }

    /**
     * Start plan execution
     *
     * @param title Plan title
     * @param userRequest User request
     */
    public void startExecution(String title, String userRequest) {
        this.title = title;
        this.userRequest = userRequest;
        this.startTime = System.currentTimeMillis();
        this.completed = false;
    }

    /**
     * Add an agent execution record
     *
     * @param record Agent execution record
     */
    public void addAgentExecutionRecord(AgentExecutionRecord record) {
        if (this.agentExecutionRecords == null) {
            this.agentExecutionRecords = new ArrayList<>();
        }
        this.agentExecutionRecords.add(record);
        updateCurrentStepIndex();
    }

    /**
     * Complete plan execution
     *
     * @param summary Execution summary
     */
    public void completeExecution(String summary) {
        this.endTime = System.currentTimeMillis();
        this.completed = true;
        this.summary = summary;
        calculateTotalTokens();
        updateCurrentStepIndex();
    }

    /**
     * Update current step index based on agent execution records
     */
    private void updateCurrentStepIndex() {
        if (agentExecutionRecords == null || agentExecutionRecords.isEmpty()) {
            this.currentStepIndex = 0;
            return;
        }

        // If completed, set to last step
        if (completed) {
            this.currentStepIndex = agentExecutionRecords.size() - 1;
            return;
        }

        // Find running step
        for (int i = 0; i < agentExecutionRecords.size(); i++) {
            AgentExecutionRecord record = agentExecutionRecords.get(i);
            if (record != null && ExecutionStatus.RUNNING.equals(record.getStatus())) {
                this.currentStepIndex = i;
                return;
            }
        }

        // Find first unfinished step
        for (int i = 0; i < agentExecutionRecords.size(); i++) {
            AgentExecutionRecord record = agentExecutionRecords.get(i);
            if (record != null && !ExecutionStatus.FINISHED.equals(record.getStatus())) {
                this.currentStepIndex = i;
                return;
            }
        }

        // All completed
        this.currentStepIndex = agentExecutionRecords.size() - 1;
    }

    /**
     * Calculate total tokens from all agent records
     */
    private void calculateTotalTokens() {
        if (agentExecutionRecords != null && !agentExecutionRecords.isEmpty()) {
            int inputTotal = 0;
            int outputTotal = 0;
            for (AgentExecutionRecord record : agentExecutionRecords) {
                if (record.getTotalInputTokens() != null) {
                    inputTotal += record.getTotalInputTokens();
                }
                if (record.getTotalOutputTokens() != null) {
                    outputTotal += record.getTotalOutputTokens();
                }
            }
            this.totalInputTokens = inputTotal;
            this.totalOutputTokens = outputTotal;
        }
    }

    /**
     * Get execution duration in milliseconds
     *
     * @return Duration or null if not complete
     */
    public Long getDuration() {
        if (startTime != null && endTime != null) {
            return endTime - startTime;
        }
        return null;
    }

    /**
     * Get number of agent execution records
     *
     * @return Number of records
     */
    public int getAgentRecordCount() {
        return agentExecutionRecords != null ? agentExecutionRecords.size() : 0;
    }

    /**
     * Get total token count
     *
     * @return Total tokens or null
     */
    public Integer getTotalTokenCount() {
        if (totalInputTokens != null && totalOutputTokens != null) {
            return totalInputTokens + totalOutputTokens;
        }
        return null;
    }

    /**
     * Get current agent execution record
     *
     * @return Current AgentExecutionRecord or null
     */
    public AgentExecutionRecord getCurrentAgentRecord() {
        if (agentExecutionRecords != null && currentStepIndex >= 0
            && currentStepIndex < agentExecutionRecords.size()) {
            return agentExecutionRecords.get(currentStepIndex);
        }
        return null;
    }

    @Override
    public String toString() {
        return "PlanExecutionRecord{" +
            "planId='" + planId + '\'' +
            ", completed=" + completed +
            ", currentStepIndex=" + currentStepIndex +
            ", agentRecordCount=" + getAgentRecordCount() +
            '}';
    }
}
