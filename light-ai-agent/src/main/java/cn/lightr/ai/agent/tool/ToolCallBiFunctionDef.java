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
package cn.lightr.ai.agent.tool;

import java.util.function.BiFunction;

/**
 * Tool definition interface (JManus-aligned)
 * Defines the contract for all agent tools.
 *
 * @param <I> Input type
 * @author Lightr
 */
public interface ToolCallBiFunctionDef<I> extends BiFunction<I, ToolContext, ToolExecuteResult> {

    /**
     * Get service group for this tool
     * Used for organizing tools into logical groups
     *
     * @return Service group name (e.g., "fs", "bash", "default")
     */
    String getServiceGroup();

    /**
     * Get tool name
     * Unique identifier for this tool within its service group
     *
     * @return Tool name
     */
    String getName();

    /**
     * Get tool description
     * Human-readable description of what this tool does
     *
     * @return Tool description
     */
    String getDescription();

    /**
     * Get description with service group prefix
     * Format: "[serviceGroup] description"
     *
     * @return Description with service group
     */
    default String getDescriptionWithServiceGroup() {
        return "[" + getServiceGroup() + "] " + getDescription();
    }

    /**
     * Get parameters JSON Schema
     * Defines the input parameters structure for this tool
     *
     * @return JSON Schema string
     */
    String getParameters();

    /**
     * Get input type
     * The Java class that represents the input parameters
     *
     * @return Input type class
     */
    Class<I> getInputType();

    /**
     * Whether the result should be returned directly to the user
     * without further LLM processing
     *
     * @return true if result should be returned directly
     */
    default boolean isReturnDirect() {
        return false;
    }

    /**
     * Whether this tool can be selected by the LLM
     * Some tools may be internal and not exposed to LLM
     *
     * @return true if tool is selectable
     */
    default boolean isSelectable() {
        return true;
    }

    /**
     * Execute the tool with given input and context
     * Implements the BiFunction interface
     *
     * @param input Tool input parameters
     * @param context Tool execution context
     * @return Execution result
     */
    @Override
    ToolExecuteResult apply(I input, ToolContext context);

    /**
     * Set current plan ID for this tool instance
     * Used for tracking and cleanup
     *
     * @param planId Plan ID
     */
    void setCurrentPlanId(String planId);

    /**
     * Set root plan ID for this tool instance
     * Used for hierarchical plan tracking
     *
     * @param rootPlanId Root plan ID
     */
    void setRootPlanId(String rootPlanId);

    /**
     * Get current tool state with error handling
     * Returns state information for debugging and monitoring
     *
     * @return Tool state info
     */
    ToolStateInfo getCurrentToolStateStringWithErrorHandler();

    /**
     * Cleanup resources for a specific plan
     * Called when a plan execution completes or is cancelled
     *
     * @param planId Plan ID to cleanup
     */
    default void cleanup(String planId) {
        // Default: no cleanup needed
    }
}