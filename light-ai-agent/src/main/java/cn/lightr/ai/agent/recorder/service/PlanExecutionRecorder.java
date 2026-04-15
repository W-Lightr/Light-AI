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

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.PlanExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.recorder.entity.ActToolInfo;

import java.util.List;

/**
 * Plan Execution Recorder Interface
 * Defines methods for recording and retrieving plan execution details
 *
 * @author Lightr
 */
public interface PlanExecutionRecorder {

    /**
     * Record the start of plan execution
     *
     * @param planId Plan ID
     * @param title Plan title
     * @param userRequest User's original request
     * @return PlanExecutionRecord created
     */
    PlanExecutionRecord recordPlanExecutionStart(String planId, String title, String userRequest);

    /**
     * Record plan completion
     *
     * @param planId Plan ID
     * @param summary Execution summary
     */
    void recordPlanCompletion(String planId, String summary);

    /**
     * Record agent execution start
     *
     * @param planId Plan ID
     * @param agentId Agent ID
     * @param agentName Agent name
     * @param agentDescription Agent description
     * @param agentRequest Agent request/task
     * @param maxSteps Maximum steps
     * @return AgentExecutionRecord created
     */
    AgentExecutionRecord recordAgentExecutionStart(String planId, String agentId, String agentName,
                                                     String agentDescription, String agentRequest, int maxSteps);

    /**
     * Record agent execution completion
     *
     * @param planId Plan ID
     * @param agentId Agent ID
     * @param result Execution result
     * @param errorMessage Error message if any
     */
    void recordAgentExecutionCompletion(String planId, String agentId, String result, String errorMessage);

    /**
     * Record thinking phase start
     *
     * @param planId Plan ID
     * @param agentId Agent ID
     * @param thinkInput Input prompt
     * @param stepNumber Current step number
     * @param roundNumber Round number within step
     * @return ThinkActRecord created
     */
    ThinkActRecord recordThinkingStart(String planId, String agentId, String thinkInput,
                                         int stepNumber, int roundNumber);

    /**
     * Record thinking phase completion
     *
     * @param planId Plan ID
     * @param thinkActId ThinkAct ID
     * @param thinkOutput LLM response
     * @param hasToolCalls Whether tool calls were requested
     * @param inputTokenCount Input token count
     * @param outputTokenCount Output token count
     * @param modelName Model name used
     */
    void recordThinkingCompletion(String planId, String thinkActId, String thinkOutput,
                                   boolean hasToolCalls, Integer inputTokenCount, Integer outputTokenCount,
                                   String modelName);

    /**
     * Record action phase start
     *
     * @param planId Plan ID
     * @param thinkActId ThinkAct ID
     */
    void recordActionStart(String planId, String thinkActId);

    /**
     * Record tool call
     *
     * @param planId Plan ID
     * @param thinkActId ThinkAct ID
     * @param toolInfo Tool call information
     */
    void recordToolCall(String planId, String thinkActId, ActToolInfo toolInfo);

    /**
     * Record tool execution result
     *
     * @param planId Plan ID
     * @param toolCallId Tool call ID
     * @param result Tool execution result
     */
    void recordToolResult(String planId, String toolCallId, String result);

    /**
     * Record action phase completion
     *
     * @param planId Plan ID
     * @param thinkActId ThinkAct ID
     * @param actionResult Combined action result
     * @param status Execution status
     */
    void recordActionCompletion(String planId, String thinkActId, String actionResult,
                                 cn.lightr.ai.agent.core.AgentState status);

    /**
     * Get plan execution record by plan ID
     *
     * @param planId Plan ID
     * @return PlanExecutionRecord or null
     */
    PlanExecutionRecord getPlanExecutionRecord(String planId);

    /**
     * Get agent execution record by agent ID
     *
     * @param planId Plan ID
     * @param agentId Agent ID
     * @return AgentExecutionRecord or null
     */
    AgentExecutionRecord getAgentExecutionRecord(String planId, String agentId);

    /**
     * Get all plan execution records
     *
     * @return List of all records
     */
    List<PlanExecutionRecord> getAllPlanExecutionRecords();

    /**
     * Clear execution record for a plan
     *
     * @param planId Plan ID
     */
    void clearExecutionRecord(String planId);

    /**
     * Clear all execution records
     */
    void clearAllExecutionRecords();

}