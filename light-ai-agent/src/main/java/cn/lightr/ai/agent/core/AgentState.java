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

/**
 * Agent state enumeration (JManus-aligned)
 * Represents the current state of an agent
 *
 * @author Lightr
 */
public enum AgentState {

    /**
     * Agent is idle, not started
     */
    IDLE,

    /**
     * Agent is running
     */
    RUNNING,

    /**
     * Agent has finished execution
     */
    FINISHED,

    /**
     * Agent was interrupted
     */
    INTERRUPTED,

    /**
     * Agent encountered an error
     */
    ERROR,

    /**
     * Agent is blocked (e.g., loop detected)
     */
    BLOCKED
}