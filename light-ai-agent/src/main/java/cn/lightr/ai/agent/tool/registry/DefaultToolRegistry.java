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
package cn.lightr.ai.agent.tool.registry;

import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.agent.tool.ToolMetadata;
import cn.lightr.ai.agent.tool.ToolRegistry;
import cn.lightr.ai.agent.tool.builtins.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.mcp.AsyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Default Tool Registry Implementation
 * Collects and manages all available tools from multiple sources
 *
 * Tool sources:
 * 1. Built-in tools (registered automatically)
 * 2. External tools (Spring Bean ToolCallBiFunctionDef)
 * 3. MCP tools (from SyncMcpToolCallbackProvider)
 *
 * @author Lightr
 */
@Slf4j
public class DefaultToolRegistry implements ToolRegistry {

    /**
     * Built-in tools registry
     */
    private final Map<String, ToolCallBiFunctionDef<?>> builtinTools = new ConcurrentHashMap<>();

    /**
     * External tools registry (from Spring beans)
     */
    private final Map<String, ToolCallBiFunctionDef<?>> externalTools = new ConcurrentHashMap<>();

    /**
     * Sync MCP tool callback provider (optional)
     */
    private SyncMcpToolCallbackProvider syncMcpToolCallbackProvider;

    /**
     * Async MCP tool callback provider (optional)
     */
    private AsyncMcpToolCallbackProvider asyncMcpToolCallbackProvider;

    /**
     * Cached MCP tool metadata
     */
    private volatile List<ToolMetadata> cachedMcpToolMetadata = new ArrayList<>();

    /**
     * Initialize and register built-in tools
     */
    public DefaultToolRegistry() {
        registerBuiltinTools();
    }

    /**
     * Constructor with Sync MCP provider
     */
    public DefaultToolRegistry(ObjectProvider<SyncMcpToolCallbackProvider> mcpProvider) {
        registerBuiltinTools();
        setSyncMcpToolCallbackProvider(mcpProvider);
    }

    /**
     * Register built-in tools
     */
    protected void registerBuiltinTools() {
        // File system tools
        // registerBuiltinTool(new ReadFileTool());
        // registerBuiltinTool(new WriteFileTool());
        // registerBuiltinTool(new ListDirectoryTool());

        // log.info("Registered {} built-in tools: {}", builtinTools.size(),
        //     builtinTools.keySet());
    }

    /**
     * Register a built-in tool
     */
    private void registerBuiltinTool(ToolCallBiFunctionDef<?> tool) {
        String key = ToolMetadata.buildKey(tool.getServiceGroup(), tool.getName());
        builtinTools.put(key, tool);
        log.debug("Registered built-in tool: {}", key);
    }

    /**
     * 注册一个外部工具 (从Spring bean)
     */
    public void registerExternalTool(ToolCallBiFunctionDef<?> tool) {
        String key = ToolMetadata.buildKey(tool.getServiceGroup(), tool.getName());
        externalTools.put(key, tool);
        log.info("Registered external tool: {} from {}", key, tool.getClass().getSimpleName());
    }

    /**
     * 注册多个外部工具
     */
    public void registerExternalTools(List<ToolCallBiFunctionDef<?>> tools) {
        for (ToolCallBiFunctionDef<?> tool : tools) {
            registerExternalTool(tool);
        }
    }

    /**
     * Set Sync MCP tool callback provider
     */
    public void setSyncMcpToolCallbackProvider(ObjectProvider<SyncMcpToolCallbackProvider> mcpProvider) {
        SyncMcpToolCallbackProvider provider = mcpProvider.getIfAvailable();
        if (provider != null) {
            this.syncMcpToolCallbackProvider = provider;
            refreshMcpTools();
            log.info("Sync MCP Tool Callback Provider configured");
        }
    }

    /**
     * Set Sync MCP tool callback provider directly
     */
    public void setSyncMcpToolCallbackProvider(SyncMcpToolCallbackProvider provider) {
        if (provider != null) {
            this.syncMcpToolCallbackProvider = provider;
            refreshMcpTools();
            log.info("Sync MCP Tool Callback Provider configured");
        }
    }

    /**
     * Set Async MCP tool callback provider
     */
    public void setAsyncMcpToolCallbackProvider(ObjectProvider<AsyncMcpToolCallbackProvider> mcpProvider) {
        AsyncMcpToolCallbackProvider provider = mcpProvider.getIfAvailable();
        if (provider != null) {
            this.asyncMcpToolCallbackProvider = provider;
            refreshMcpTools();
            log.info("Async MCP Tool Callback Provider configured");
        }
    }

    /**
     * Set Async MCP tool callback provider directly
     */
    public void setAsyncMcpToolCallbackProvider(AsyncMcpToolCallbackProvider provider) {
        if (provider != null) {
            this.asyncMcpToolCallbackProvider = provider;
            refreshMcpTools();
            log.info("Async MCP Tool Callback Provider configured");
        }
    }

    /**
     * Refresh MCP tools cache from both Sync and Async providers
     */
    private void refreshMcpTools() {
        List<ToolMetadata> mcpTools = new ArrayList<>();

        // Sync MCP tools
        if (syncMcpToolCallbackProvider != null) {
            try {
                ToolCallback[] callbacks = syncMcpToolCallbackProvider.getToolCallbacks();
                if (callbacks != null && callbacks.length > 0) {
                    for (ToolCallback callback : callbacks) {
                        String name = callback.getToolDefinition().name();
                        mcpTools.add(new ToolMetadata(
                            name,
                            name,
                            callback.getToolDefinition().description(),
                            null,
                            ToolMetadata.ToolSource.MCP,
                            null
                        ));
                    }
                    log.info("Loaded {} Sync MCP tools", callbacks.length);
                }
            } catch (Exception e) {
                log.warn("Failed to refresh Sync MCP tools: {}", e.getMessage());
            }
        }

        // Async MCP tools
        if (asyncMcpToolCallbackProvider != null) {
            try {
                ToolCallback[] callbacks = asyncMcpToolCallbackProvider.getToolCallbacks();
                if (callbacks != null && callbacks.length > 0) {
                    for (ToolCallback callback : callbacks) {
                        String name = callback.getToolDefinition().name();
                        mcpTools.add(new ToolMetadata(
                            name,
                            name,
                            callback.getToolDefinition().description(),
                            null,
                            ToolMetadata.ToolSource.MCP,
                            null
                        ));
                    }
                    log.info("Loaded {} Async MCP tools", callbacks.length);
                }
            } catch (Exception e) {
                log.warn("Failed to refresh Async MCP tools: {}", e.getMessage());
            }
        }

        cachedMcpToolMetadata = mcpTools;
        log.info("Total MCP tools: {}", cachedMcpToolMetadata.size());
    }

    // ==================== ToolRegistry Interface Implementation ====================

    @Override
    public List<ToolMetadata> getAllTools() {
        List<ToolMetadata> allTools = new ArrayList<>();

        // Built-in tools
        builtinTools.forEach((key, tool) ->
            allTools.add(ToolMetadata.fromToolDef(tool, ToolMetadata.ToolSource.BUILTIN)));

        // External tools
        externalTools.forEach((key, tool) ->
            allTools.add(ToolMetadata.fromToolDef(tool, ToolMetadata.ToolSource.EXTERNAL)));

        // MCP tools
        allTools.addAll(cachedMcpToolMetadata);

        return allTools;
    }

    @Override
    public List<ToolMetadata> getToolsBySource(ToolMetadata.ToolSource source) {
        switch (source) {
            case BUILTIN:
                return builtinTools.values().stream()
                    .map(tool -> ToolMetadata.fromToolDef(tool, ToolMetadata.ToolSource.BUILTIN))
                    .collect(Collectors.toList());
            case EXTERNAL:
                return externalTools.values().stream()
                    .map(tool -> ToolMetadata.fromToolDef(tool, ToolMetadata.ToolSource.EXTERNAL))
                    .collect(Collectors.toList());
            case MCP:
                return new ArrayList<>(cachedMcpToolMetadata);
            default:
                return new ArrayList<>();
        }
    }

    @Override
    public ToolMetadata getToolMetadata(String key) {
        // Check built-in
        ToolCallBiFunctionDef<?> builtin = builtinTools.get(key);
        if (builtin != null) {
            return ToolMetadata.fromToolDef(builtin, ToolMetadata.ToolSource.BUILTIN);
        }

        // Check external
        ToolCallBiFunctionDef<?> external = externalTools.get(key);
        if (external != null) {
            return ToolMetadata.fromToolDef(external, ToolMetadata.ToolSource.EXTERNAL);
        }

        // Check MCP
        return cachedMcpToolMetadata.stream()
            .filter(meta -> meta.getKey().equals(key))
            .findFirst()
            .orElse(null);
    }

    @Override
    public Map<String, ToolCallBiFunctionDef<?>> getToolsByKeys(List<String> keys) {
        Map<String, ToolCallBiFunctionDef<?>> result = new HashMap<>();

        if (keys == null || keys.isEmpty()) {
            return result;
        }

        for (String key : keys) {
            ToolCallBiFunctionDef<?> tool = getTool(key);
            if (tool != null) {
                result.put(key, tool);
            } else {
                log.warn("Tool not found for key: {}", key);
            }
        }

        return result;
    }

    @Override
    public ToolCallBiFunctionDef<?> getTool(String key) {
        // Check built-in first
        ToolCallBiFunctionDef<?> tool = builtinTools.get(key);
        if (tool != null) {
            return tool;
        }

        // Check external
        tool = externalTools.get(key);
        if (tool != null) {
            return tool;
        }

        // MCP tools are handled separately (via ToolCallbackProvider)
        // MCP tools cannot be returned as ToolCallBiFunctionDef
        // They need to be merged in ToolCallbackProvider

        return null;
    }

    @Override
    public boolean hasTool(String key) {
        return builtinTools.containsKey(key)
            || externalTools.containsKey(key)
            || cachedMcpToolMetadata.stream().anyMatch(meta -> meta.getKey().equals(key));
    }

    @Override
    public int getToolCount() {
        return builtinTools.size() + externalTools.size() + cachedMcpToolMetadata.size();
    }

    @Override
    public List<ToolMetadata> searchTools(String namePattern) {
        if (namePattern == null || namePattern.isEmpty()) {
            return getAllTools();
        }

        String lowerPattern = namePattern.toLowerCase();
        return getAllTools().stream()
            .filter(meta -> meta.getName().toLowerCase().contains(lowerPattern)
                || meta.getKey().toLowerCase().contains(lowerPattern)
                || (meta.getDescription() != null && meta.getDescription().toLowerCase().contains(lowerPattern)))
            .collect(Collectors.toList());
    }

    @Override
    public List<ToolMetadata> getToolsByServiceGroup(String serviceGroup) {
        return getAllTools().stream()
            .filter(meta -> serviceGroup != null && serviceGroup.equals(meta.getServiceGroup()))
            .collect(Collectors.toList());
    }

    // ==================== Utility Methods ====================

    /**
     * Get all tool keys (for quick reference)
     */
    @Override
    public Set<String> getAllToolKeys() {
        return getAllTools().stream()
            .map(ToolMetadata::getKey)
            .collect(Collectors.toSet());
    }

    /**
     * Get built-in tools map
     */
    public Map<String, ToolCallBiFunctionDef<?>> getBuiltinToolsMap() {
        return new HashMap<>(builtinTools);
    }

    /**
     * Get external tools map
     */
    public Map<String, ToolCallBiFunctionDef<?>> getExternalToolsMap() {
        return new HashMap<>(externalTools);
    }

    /**
     * Clear all external tools
     */
    public void clearExternalTools() {
        externalTools.clear();
        log.info("External tools cleared");
    }
}
