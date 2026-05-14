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
import cn.lightr.ai.agent.tool.registry.DefaultToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.mcp.AsyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tool callback provider (JManus-aligned)
 * Converts ToolCallBiFunctionDef to Spring AI ToolCallback
 *
 * Now uses ToolRegistry as the single source of tools
 *
 * @author Lightr
 */
@Slf4j
public class ToolCallbackProvider {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Tool Registry - single source of all tools
     */
    private ToolRegistry toolRegistry;

    /**
     * Temporary tools registered for this provider (not in ToolRegistry)
     * Used when tools are passed via Agent builder
     */
    private final Map<String, ToolCallBackContext> tempToolsMap = new ConcurrentHashMap<>();

    /**
     * Sync MCP Tool Callback Provider (optional)
     */
    private SyncMcpToolCallbackProvider syncMcpToolCallbackProvider;

    /**
     * Async MCP Tool Callback Provider (optional)
     */
    private AsyncMcpToolCallbackProvider asyncMcpToolCallbackProvider;

    /**
     * Cached MCP tool callbacks
     */
    private volatile List<ToolCallback> cachedMcpCallbacks = new ArrayList<>();

    /**
     * Default constructor
     */
    public ToolCallbackProvider() {
    }

    /**
     * Constructor with ToolRegistry
     */
    public ToolCallbackProvider(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
        log.info("ToolCallbackProvider initialized with ToolRegistry");
    }

    /**
     * Set ToolRegistry as the single source of tools
     */
    public void setToolRegistry(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
        log.info("ToolRegistry configured as tool source");
    }

    /**
     * Register a temporary tool (not added to ToolRegistry)
     * Used when tools are passed via Agent builder
     */
    public void registerTool(ToolCallBiFunctionDef<?> tool) {
        String qualifiedKey = buildQualifiedKey(tool);
        ToolCallback callback = createToolCallback(tool);
        ToolCallBackContext context = ToolCallBackContext.of(callback, tool);
        tempToolsMap.put(qualifiedKey, context);
        log.debug("Registered temporary tool: {}", qualifiedKey);
    }

    /**
     * Register multiple temporary tools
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
     * Merges: ToolRegistry tools + temporary tools + MCP tools
     *
     * @param toolKeys Tool keys (null = all, empty list = no tools)
     * @return List of tool callbacks
     */
    public List<ToolCallback> getToolCallbacks(List<String> toolKeys) {
        List<ToolCallback> allCallbacks = new ArrayList<>();
        Set<String> addedNames = new HashSet<>();  // 用于去重

        // 空列表表示显式无工具，直接返回空
        if (toolKeys != null && toolKeys.isEmpty()) {
            log.debug("Explicitly no tools requested (empty toolKeys)");
            return allCallbacks;
        }

        // 1. Temporary tools 优先（registered via Agent builder）
        //    临时工具优先于 ToolRegistry，避免同名工具重复
        if (toolKeys == null) {
            for (ToolCallBackContext ctx : tempToolsMap.values()) {
                String name = ctx.getToolCallback().getToolDefinition().name();
                if (addedNames.add(name)) {
                    allCallbacks.add(ctx.getToolCallback());
                }
            }
        } else {
            for (String key : toolKeys) {
                ToolCallBackContext context = tempToolsMap.get(key);
                if (context != null) {
                    String name = context.getToolCallback().getToolDefinition().name();
                    if (addedNames.add(name)) {
                        allCallbacks.add(context.getToolCallback());
                    }
                }
            }
        }

        // 2. From ToolRegistry (if available) — 跳过已添加的同名工具
        if (toolRegistry != null) {
            if (toolKeys == null) {
                Map<String, ToolCallBiFunctionDef<?>> registryTools =
                    ((DefaultToolRegistry) toolRegistry).getBuiltinToolsMap();
                registryTools.putAll(((DefaultToolRegistry) toolRegistry).getExternalToolsMap());

                for (Map.Entry<String, ToolCallBiFunctionDef<?>> entry : registryTools.entrySet()) {
                    ToolCallback cb = createToolCallback(entry.getValue());
                    if (addedNames.add(cb.getToolDefinition().name())) {
                        allCallbacks.add(cb);
                    }
                }
            } else {
                Map<String, ToolCallBiFunctionDef<?>> selectedTools = toolRegistry.getToolsByKeys(toolKeys);
                for (ToolCallBiFunctionDef<?> tool : selectedTools.values()) {
                    ToolCallback cb = createToolCallback(tool);
                    if (addedNames.add(cb.getToolDefinition().name())) {
                        allCallbacks.add(cb);
                    }
                }
            }
        }

        // 3. MCP tools (按 toolKeys 过滤) — 跳过已添加的同名工具
        if (toolKeys == null) {
            for (ToolCallback mcpCb : getMcpToolCallbacks()) {
                if (addedNames.add(mcpCb.getToolDefinition().name())) {
                    allCallbacks.add(mcpCb);
                }
            }
        } else {
            for (ToolCallback mcpCallback : getMcpToolCallbacks()) {
                String mcpKey = mcpCallback.getToolDefinition().name();
                if (toolKeys.contains(mcpKey) && addedNames.add(mcpKey)) {
                    allCallbacks.add(mcpCallback);
                }
            }
        }

        log.debug("Returning {} tool callbacks for toolKeys: {}", allCallbacks.size(),
            toolKeys == null ? "all" : toolKeys);

        return allCallbacks;
    }

    /**
     * Get MCP tool callbacks (lazy load from both Sync and Async providers)
     */
    public List<ToolCallback> getMcpToolCallbacks() {
        List<ToolCallback> mcpCallbacks = new ArrayList<>();

        // Sync MCP tools
        if (syncMcpToolCallbackProvider != null) {
            try {
                ToolCallback[] callbacks = syncMcpToolCallbackProvider.getToolCallbacks();
                if (callbacks != null && callbacks.length > 0) {
                    mcpCallbacks.addAll(Arrays.asList(callbacks));
                    log.debug("Loaded {} Sync MCP tools", callbacks.length);
                }
            } catch (Exception e) {
                log.warn("Failed to get Sync MCP tool callbacks", e);
            }
        }

        // Async MCP tools
        if (asyncMcpToolCallbackProvider != null) {
            try {
                ToolCallback[] callbacks = asyncMcpToolCallbackProvider.getToolCallbacks();
                if (callbacks != null && callbacks.length > 0) {
                    mcpCallbacks.addAll(Arrays.asList(callbacks));
                    log.debug("Loaded {} Async MCP tools", callbacks.length);
                }
            } catch (Exception e) {
                log.warn("Failed to get Async MCP tool callbacks", e);
            }
        }

        cachedMcpCallbacks = mcpCallbacks;
        return cachedMcpCallbacks;
    }

    /**
     * Set Sync MCP Tool Callback Provider
     */
    public void setSyncMcpToolCallbackProvider(SyncMcpToolCallbackProvider provider) {
        this.syncMcpToolCallbackProvider = provider;
        log.info("Sync MCP Tool Callback Provider configured");
    }

    /**
     * Set Async MCP Tool Callback Provider
     */
    public void setAsyncMcpToolCallbackProvider(AsyncMcpToolCallbackProvider provider) {
        this.asyncMcpToolCallbackProvider = provider;
        log.info("Async MCP Tool Callback Provider configured");
    }

    /**
     * Legacy method for backward compatibility
     */
    public void setMcpToolCallbackProvider(SyncMcpToolCallbackProvider provider) {
        setSyncMcpToolCallbackProvider(provider);
    }

    /**
     * Get tool callback context
     */
    public ToolCallBackContext getToolCallBackContext(String toolKey) {
        // Check temp tools first
        ToolCallBackContext context = tempToolsMap.get(toolKey);
        if (context != null) {
            return context;
        }

        // Check ToolRegistry
        if (toolRegistry != null) {
            ToolCallBiFunctionDef<?> tool = toolRegistry.getTool(toolKey);
            if (tool != null) {
                return ToolCallBackContext.of(createToolCallback(tool), tool);
            }
        }

        return null;
    }

    /**
     * Get all tool callback contexts
     */
    public Map<String, ToolCallBackContext> getAllToolCallBackContexts() {
        // 临时工具优先，避免与 ToolRegistry 中的同名工具冲突
        Map<String, ToolCallBackContext> allContexts = new HashMap<>(tempToolsMap);

        if (toolRegistry != null) {
            Map<String, ToolCallBiFunctionDef<?>> registryTools =
                ((DefaultToolRegistry) toolRegistry).getBuiltinToolsMap();
            registryTools.putAll(((DefaultToolRegistry) toolRegistry).getExternalToolsMap());

            for (Map.Entry<String, ToolCallBiFunctionDef<?>> entry : registryTools.entrySet()) {
                ToolCallback cb = createToolCallback(entry.getValue());
                String cbName = cb.getToolDefinition().name();
                // 跳过已存在的同名工具（临时工具优先）
                if (!allContexts.containsKey(cbName)) {
                    ToolCallBackContext context = ToolCallBackContext.of(cb, entry.getValue());
                    allContexts.put(cbName, context);
                }
            }
        }

        return allContexts;
    }

    /**
     * Get all registered tool keys (including MCP tools)
     */
    public Set<String> getToolKeys() {
        Set<String> allKeys = new HashSet<>(tempToolsMap.keySet());

        if (toolRegistry != null) {
            allKeys.addAll(toolRegistry.getAllToolKeys());
        }

        // Add MCP tool names
        for (ToolCallback callback : cachedMcpCallbacks) {
            allKeys.add(callback.getToolDefinition().name());
        }

        return allKeys;
    }

    /**
     * Get tool count (including MCP tools)
     */
    public int getToolCount() {
        int count = tempToolsMap.size();
        if (toolRegistry != null) {
            count += toolRegistry.getToolCount();
        }
        count += cachedMcpCallbacks.size();
        return count;
    }

    /**
     * Check if tool is available
     */
    public boolean hasTool(String toolKey) {
        if (tempToolsMap.containsKey(toolKey)) {
            return true;
        }
        if (toolRegistry != null && toolRegistry.hasTool(toolKey)) {
            return true;
        }
        return false;
    }

    /**
     * Clear temporary tools
     */
    public void clear() {
        tempToolsMap.clear();
        log.debug("Cleared temporary tools");
    }
}