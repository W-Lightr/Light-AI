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

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * Tool execution context (JManus-aligned)
 * Provides context information for tool execution
 *
 * @author Lightr
 */
@Data
@Builder
public class ToolContext {

    /**
     * Current plan ID
     */
    private String planId;

    /**
     * Tool call ID (unique identifier for this tool call)
     */
    private String toolCallId;

    /**
     * Plan depth (for nested plans)
     */
    private int planDepth;

    /**
     * Additional tool context map
     */
    @Builder.Default
    private Map<String, Object> toolContextMap = new HashMap<>();

    /**
     * Session ID for this execution
     */
    private String sessionId;

    /**
     * Root plan ID (top-level plan)
     */
    private String rootPlanId;

    /**
     * Debug mode flag
     */
    @Builder.Default
    private boolean debugMode = false;

    /**
     * Get context value
     *
     * @param key Key
     * @return Value or null
     */
    public Object get(String key) {
        return toolContextMap != null ? toolContextMap.get(key) : null;
    }

    /**
     * Put context value
     *
     * @param key Key
     * @param value Value
     */
    public void put(String key, Object value) {
        if (toolContextMap == null) {
            toolContextMap = new HashMap<>();
        }
        toolContextMap.put(key, value);
    }

    /**
     * Check if context contains key
     *
     * @param key Key
     * @return true if contains
     */
    public boolean contains(String key) {
        return toolContextMap != null && toolContextMap.containsKey(key);
    }
}