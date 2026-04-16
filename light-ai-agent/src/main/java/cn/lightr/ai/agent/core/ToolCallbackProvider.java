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

import cn.lightr.ai.agent.tool.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.*;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tool callback provider (JManus-aligned)
 * Provides Spring AI ToolCallback from ToolCallBiFunctionDef
 *
 * Supports MCP tool integration via SyncMcpToolCallbackProvider
 *
 * @author Lightr
 */
@Slf4j
public class ToolCallbackProvider {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, ToolCallBackContext> toolCallBackContextMap = new ConcurrentHashMap<>();

    /**
     * MCP Tool Callback Provider (optional, injected by Spring if available)
     * When configured, MCP tools are automatically discovered and merged
     */
    private org.springframework.ai.mcp.SyncMcpToolCallbackProvider mcpToolCallbackProvider;

    /**
     * Cached MCP tool callbacks (refreshed when MCP provider changes)
     */
    private volatile List<ToolCallback> cachedMcpCallbacks = new ArrayList<>();

    /**
     * Register a tool
     *
     * @param tool Tool to register
     */
    public void registerTool(ToolCallBiFunctionDef<?> tool) {
        String qualifiedKey = buildQualifiedKey(tool);
        ToolCallback callback = createToolCallback(tool);
        ToolCallBackContext context = ToolCallBackContext.of(callback, tool);
        toolCallBackContextMap.put(qualifiedKey, context);
        log.debug("Registered tool: {}", qualifiedKey);
    }

    /**
     * Register multiple tools
     *
     * @param tools Tools to register
     */
    public void registerTools(List<ToolCallBiFunctionDef<?>> tools) {
        for (ToolCallBiFunctionDef<?> tool : tools) {
            registerTool(tool);
        }
    }

    /**
     * Build qualified key for tool
     */
    private String buildQualifiedKey(ToolCallBiFunctionDef<?> tool) {
        String serviceGroup = tool.getServiceGroup();
        String name = tool.getName();

        if (serviceGroup != null && !serviceGroup.isEmpty() && !"default".equals(serviceGroup)) {
            return serviceGroup + "-" + name;
        }
        return name;
    }

    /**
     * Create ToolCallback from ToolCallBiFunctionDef
     */
    public ToolCallback createToolCallback(ToolCallBiFunctionDef<?> toolDef) {
        return new ToolCallback() {

            private final ToolDefinition definition = ToolDefinition.builder()
                .name(buildQualifiedKey(toolDef))
                .description(toolDef.getDescriptionWithServiceGroup())
                .inputSchema(toolDef.getParameters())
                .build();

            @Override
            @SuppressWarnings("unchecked")
            public String call(String toolInput) {
                try {
                    Object input = parseInput(toolDef, toolInput);
                    ToolContext context = ToolContext.builder().build();
                    // Type safe due to parseInput returning correct type for toolDef
                    ToolExecuteResult result = ((ToolCallBiFunctionDef<Object>) toolDef).apply(input, context);

                    if (result == null) {
                        return "";
                    }

                    if (result.getOutput() != null) {
                        return result.getOutput();
                    }

                    return objectMapper.writeValueAsString(Map.of("success", true));

                } catch (Exception e) {
                    log.error("Error calling tool: {}", toolDef.getName(), e);
                    return "{\"error\": \"" + escapeJson(e.getMessage()) + "\"}";
                }
            }

            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }
        };
    }

    /**
     * Parse input for tool
     */
    private Object parseInput(ToolCallBiFunctionDef<?> toolDef, String toolInput) {
        if (toolInput == null || toolInput.isEmpty()) {
            return null;
        }

        Class<?> inputType = toolDef.getInputType();
        if (inputType == null || inputType == Void.class) {
            return null;
        }

        if (inputType == String.class) {
            return toolInput;
        }

        try {
            return objectMapper.readValue(toolInput, inputType);
        } catch (Exception e) {
            log.warn("Failed to parse tool input: {}", toolInput, e);
            return toolInput;
        }
    }

    /**
     * Escape JSON string
     */
    private String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r");
    }

    /**
     * Get tool callbacks for specified keys
     *
     * @param toolKeys Tool keys (null or empty = all)
     * @return List of tool callbacks
     */
    public List<ToolCallback> getToolCallbacks(List<String> toolKeys) {
        List<ToolCallback> allCallbacks = new ArrayList<>();

        // Add registered tools
        if (toolKeys == null || toolKeys.isEmpty()) {
            allCallbacks.addAll(toolCallBackContextMap.values().stream()
                .map(ToolCallBackContext::getToolCallback)
                .toList());
        } else {
            for (String key : toolKeys) {
                ToolCallBackContext context = findToolContext(key);
                if (context != null && context.hasToolCallback()) {
                    allCallbacks.add(context.getToolCallback());
                }
            }
        }

        // Merge MCP tools if available
        allCallbacks.addAll(getMcpToolCallbacks());

        return allCallbacks;
    }

    /**
     * Get MCP tool callbacks (lazy load)
     */
    public List<ToolCallback> getMcpToolCallbacks() {
        if (mcpToolCallbackProvider == null) {
            return cachedMcpCallbacks;
        }

        // Refresh cache if MCP provider exists
        try {
            ToolCallback[] mcpCallbacks = mcpToolCallbackProvider.getToolCallbacks();
            if (mcpCallbacks != null && mcpCallbacks.length > 0) {
                cachedMcpCallbacks = Arrays.asList(mcpCallbacks);
                log.info("Loaded {} MCP tools: {}", mcpCallbacks.length,
                    Arrays.stream(mcpCallbacks).map(c -> c.getToolDefinition().name()).toList());
            }
        } catch (Exception e) {
            log.warn("Failed to get MCP tool callbacks", e);
        }

        return cachedMcpCallbacks;
    }

    /**
     * Set MCP Tool Callback Provider (for Spring injection)
     */
    public void setMcpToolCallbackProvider(org.springframework.ai.mcp.SyncMcpToolCallbackProvider provider) {
        this.mcpToolCallbackProvider = provider;
        // Clear cache to force refresh
        this.cachedMcpCallbacks = new ArrayList<>();
        log.info("MCP Tool Callback Provider configured");
    }

    /**
     * Get tool callback context
     *
     * @param toolKey Tool key
     * @return Tool callback context or null
     */
    public ToolCallBackContext getToolCallBackContext(String toolKey) {
        return findToolContext(toolKey);
    }

    /**
     * Get all tool callback contexts
     *
     * @return Map of tool contexts
     */
    public Map<String, ToolCallBackContext> getAllToolCallBackContexts() {
        return new HashMap<>(toolCallBackContextMap);
    }

    /**
     * Find tool context by key (supports both qualified and unqualified names)
     */
    private ToolCallBackContext findToolContext(String toolKey) {
        // Try exact match first
        ToolCallBackContext context = toolCallBackContextMap.get(toolKey);
        if (context != null) {
            return context;
        }

        // Try to find by unqualified name
        for (Map.Entry<String, ToolCallBackContext> entry : toolCallBackContextMap.entrySet()) {
            String qualifiedKey = entry.getKey();
            int hyphenIndex = qualifiedKey.lastIndexOf('-');
            if (hyphenIndex > 0 && hyphenIndex < qualifiedKey.length() - 1) {
                String namePart = qualifiedKey.substring(hyphenIndex + 1);
                if (namePart.equals(toolKey)) {
                    return entry.getValue();
                }
            }
        }

        return null;
    }

    /**
     * Get all registered tool keys (including MCP tools)
     *
     * @return Set of tool keys
     */
    public Set<String> getToolKeys() {
        Set<String> allKeys = new HashSet<>(toolCallBackContextMap.keySet());

        // Add MCP tool names
        List<ToolCallback> mcpCallbacks = getMcpToolCallbacks();
        for (ToolCallback callback : mcpCallbacks) {
            allKeys.add(callback.getToolDefinition().name());
        }

        return allKeys;
    }

    /**
     * Get tool count (including MCP tools)
     *
     * @return Number of registered tools + MCP tools
     */
    public int getToolCount() {
        return toolCallBackContextMap.size() + getMcpToolCallbacks().size();
    }

    /**
     * Check if tool is registered
     *
     * @param toolKey Tool key
     * @return true if registered
     */
    public boolean hasTool(String toolKey) {
        return findToolContext(toolKey) != null;
    }

    /**
     * Unregister a tool
     *
     * @param toolKey Tool key
     */
    public void unregisterTool(String toolKey) {
        toolCallBackContextMap.remove(toolKey);
        log.debug("Unregistered tool: {}", toolKey);
    }

    /**
     * Clear all tools
     */
    public void clear() {
        toolCallBackContextMap.clear();
        log.debug("Cleared all tools");
    }
}