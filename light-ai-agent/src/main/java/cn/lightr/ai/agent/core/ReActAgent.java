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
import cn.lightr.ai.core.client.LightAIClient;

import java.util.concurrent.CompletableFuture;

/**
 * Abstract ReAct Agent (JManus-aligned)
 * Implements the ReAct (Reasoning + Acting) pattern
 *
 * @author Lightr
 */
public abstract class ReActAgent extends BaseAgent {

    /**
     * Constructor
     *
     * @param name Agent name
     * @param description Agent description
     * @param properties Agent properties
     * @param aiClient AI client
     * @param providerId Provider ID
     */
    protected ReActAgent(String name, String description, AgentProperties properties,
                         LightAIClient aiClient, String providerId) {
        super(name, description, properties, aiClient, providerId);
    }

    /**
     * Abstract method to get last response text
     * Subclasses should implement this to return the AI's response
     *
     * @return Last response text
     */
    protected abstract String getLastResponseText();

    /**
     * Think phase
     * Analyze current state and decide whether action is needed
     *
     * @return true if action should be taken, false otherwise
     */
    protected abstract boolean think();

    /**
     * Act phase
     * Execute specific actions based on think() decisions
     *
     * @return CompletableFuture with action result
     */
    protected abstract CompletableFuture<AgentExecResult> act();

    /**
     * Execute a complete think-act step
     *
     * @return CompletableFuture with step result
     */
    @Override
    protected CompletableFuture<AgentExecResult> step() {
        try {
            // Think phase
            boolean shouldAct = think();

            if (!shouldAct) {
                // LLM 没有工具调用，表示任务完成或无法继续
                // 直接结束 Agent 执行，返回 AI 的实际响应
                String responseText = getLastResponseText();
                return CompletableFuture.completedFuture(
                    new AgentExecResult(responseText != null && !responseText.isEmpty()
                        ? responseText
                        : "Task completed",
                        AgentState.FINISHED));
            }

            // Act phase
            return act();

        } catch (TaskInterruptedException e) {
            // Agent was interrupted
            return CompletableFuture.completedFuture(
                new AgentExecResult("Agent execution interrupted: " + e.getMessage(), AgentState.INTERRUPTED));
        }
    }

    /**
     * Task interrupted exception
     */
    public static class TaskInterruptedException extends RuntimeException {
        public TaskInterruptedException(String message) {
            super(message);
        }
    }
}