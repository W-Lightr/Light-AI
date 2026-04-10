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

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Agent execution result (JManus-aligned)
 * Represents the result of an agent execution
 *
 * @author Lightr
 */
@Data
public class AgentExecResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Result content
     */
    private String result;

    /**
     * Final state
     */
    private AgentState state;

    /**
     * List of results from each step
     */
    private List<AgentExecResult> results;

    /**
     * Default constructor
     */
    public AgentExecResult() {
        this.results = new ArrayList<>();
    }

    /**
     * Constructor with result and state
     *
     * @param result Result content
     * @param state Final state
     */
    public AgentExecResult(String result, AgentState state) {
        this.result = result;
        this.state = state;
        this.results = new ArrayList<>();
    }

    /**
     * Constructor with result, state, and results list
     *
     * @param result Result content
     * @param state Final state
     * @param results Results list
     */
    public AgentExecResult(String result, AgentState state, List<AgentExecResult> results) {
        this.result = result;
        this.state = state;
        this.results = results != null ? new ArrayList<>(results) : new ArrayList<>();
    }

    /**
     * Create a finished result
     *
     * @param result Result content
     * @return Finished result
     */
    public static AgentExecResult finished(String result) {
        return new AgentExecResult(result, AgentState.FINISHED);
    }

    /**
     * Create an interrupted result
     *
     * @param result Result content
     * @return Interrupted result
     */
    public static AgentExecResult interrupted(String result) {
        return new AgentExecResult(result, AgentState.INTERRUPTED);
    }

    /**
     * Create an error result
     *
     * @param result Error message
     * @return Error result
     */
    public static AgentExecResult error(String result) {
        return new AgentExecResult(result, AgentState.ERROR);
    }

    /**
     * Check if this result represents a terminal state
     *
     * @return true if terminal
     */
    public boolean isTerminal() {
        return state == AgentState.FINISHED ||
               state == AgentState.INTERRUPTED ||
               state == AgentState.ERROR ||
               state == AgentState.BLOCKED;
    }
}