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

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tool Registry Interface
 * Central registry for all available tools (built-in, external, MCP)
 *
 * User can query available tools and select specific ones for Agent creation
 *
 * @author Lightr
 */
public interface ToolRegistry {

    /**
     * Get all available tool metadata
     * Includes built-in, external implementation, and MCP tools
     *
     * @return List of all tool metadata
     */
    List<ToolMetadata> getAllTools();

    /**
     * Get tool metadata by source type
     *
     * @param source Tool source type
     * @return List of tool metadata for the source
     */
    List<ToolMetadata> getToolsBySource(ToolMetadata.ToolSource source);

    /**
     * Get tool metadata by key
     *
     * @param key Tool key (qualified name)
     * @return Tool metadata or null if not found
     */
    ToolMetadata getToolMetadata(String key);

    /**
     * Get tool definitions by keys
     * Returns actual tool instances for Agent creation
     *
     * @param keys List of tool keys to retrieve
     * @return Map of tool key to ToolCallBiFunctionDef
     */
    Map<String, ToolCallBiFunctionDef<?>> getToolsByKeys(List<String> keys);

    /**
     * Get a single tool definition by key
     *
     * @param key Tool key
     * @return Tool definition or null if not found
     */
    ToolCallBiFunctionDef<?> getTool(String key);

    /**
     * Check if a tool is available
     *
     * @param key Tool key
     * @return true if tool is registered
     */
    boolean hasTool(String key);

    /**
     * Get total count of registered tools
     *
     * @return Number of tools
     */
    int getToolCount();

    /**
     * Get all tool keys (for quick reference)
     *
     * @return Set of all tool keys
     */
    Set<String> getAllToolKeys();

    /**
     * Search tools by name pattern
     *
     * @param namePattern Name pattern (supports partial match)
     * @return List of matching tool metadata
     */
    List<ToolMetadata> searchTools(String namePattern);

    /**
     * Get tools by service group
     *
     * @param serviceGroup Service group name
     * @return List of tool metadata in the group
     */
    List<ToolMetadata> getToolsByServiceGroup(String serviceGroup);
}