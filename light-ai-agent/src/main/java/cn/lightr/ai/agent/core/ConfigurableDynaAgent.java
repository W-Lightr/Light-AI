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
import cn.lightr.ai.agent.service.*;
import cn.lightr.ai.agent.tool.TerminateTool;
import cn.lightr.ai.agent.tool.ToolCallBackContext;
import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.core.client.LightAIClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Configurable Dynamic Agent (JManus-aligned)
 * A flexible agent that allows passing tool lists dynamically
 *
 * @author Lightr
 */
@Slf4j
public class ConfigurableDynaAgent extends DynamicAgent {

    private List<ToolCallBiFunctionDef<?>> configuredTools;

    /**
     * Constructor
     *
     * @param name Agent name
     * @param description Agent description
     * @param nextStepPrompt Next step prompt
     * @param availableToolKeys Available tool keys (can be null/empty for all tools)
     * @param properties Agent properties
     * @param aiClient AI client
     * @param providerId Provider ID
     * @param streamingResponseHandler Streaming response handler
     * @param conversationMemoryLimitService Memory limit service
     * @param agentInterruptionHelper Interruption helper
     * @param parallelExecutionService Parallel execution service
     */
    public ConfigurableDynaAgent(
            String name,
            String description,
            String nextStepPrompt,
            List<String> availableToolKeys,
            AgentProperties properties,
            LightAIClient aiClient,
            String providerId,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService) {

        super(name, description, nextStepPrompt, availableToolKeys,
              properties, aiClient, providerId,
              streamingResponseHandler, conversationMemoryLimitService,
              agentInterruptionHelper, parallelExecutionService);

        this.configuredTools = new ArrayList<>();
    }

    /**
     * Constructor with configured tools
     *
     * @param name Agent name
     * @param description Agent description
     * @param nextStepPrompt Next step prompt
     * @param tools List of tools to use
     * @param properties Agent properties
     * @param aiClient AI client
     * @param providerId Provider ID
     * @param streamingResponseHandler Streaming response handler
     * @param conversationMemoryLimitService Memory limit service
     * @param agentInterruptionHelper Interruption helper
     * @param parallelExecutionService Parallel execution service
     */
    public ConfigurableDynaAgent(
            String name,
            String description,
            String nextStepPrompt,
            Collection<ToolCallBiFunctionDef<?>> tools,
            AgentProperties properties,
            LightAIClient aiClient,
            String providerId,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService) {

        super(name, description, nextStepPrompt, null,
              properties, aiClient, providerId,
              streamingResponseHandler, conversationMemoryLimitService,
              agentInterruptionHelper, parallelExecutionService);

        this.configuredTools = new ArrayList<>();
        if (tools != null) {
            this.configuredTools.addAll(tools);
            // Don't auto-initialize here - let AgentBuilderFactory control the timing
            // to properly merge MCP tools first
        }
    }


    /**
     * Initialize tool provider with configured tools
     * Uses existing ToolCallbackProvider if already set (e.g., from Spring injection with MCP tools)
     */
    public void initializeToolProvider() {
        // Use existing provider if already set (e.g., with MCP tools injected)
        ToolCallbackProvider provider = toolCallbackProvider;
        if (provider == null) {
            provider = new ToolCallbackProvider();
        }

        // Register configured tools
        for (ToolCallBiFunctionDef<?> tool : configuredTools) {
            provider.registerTool(tool);
        }

        // Auto-add TerminateTool if not present
        if (!hasTerminableTool()) {
            TerminateTool terminateTool = new TerminateTool(getCurrentPlanId(), "message", new com.fasterxml.jackson.databind.ObjectMapper());
            provider.registerTool(terminateTool);
            log.debug("Auto-added TerminateTool to agent {}", getName());
        }

        setToolCallbackProvider(provider);
        log.info("Agent {} initialized with {} tools", getName(), provider.getToolCount());
    }

    /**
     * Check if there's already a terminable tool
     */
    protected boolean hasTerminableTool() {
        for (ToolCallBiFunctionDef<?> tool : configuredTools) {
            if (tool instanceof cn.lightr.ai.agent.tool.TerminableTool) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<ToolCallback> getToolCallList() {
        if (toolCallbackProvider == null) {
            return Collections.emptyList();
        }

        // Use ToolCallbackProvider.getToolCallbacks() which includes MCP tools
        // Pass null to get all tools (both registered and MCP)
        List<ToolCallback> callbacks = toolCallbackProvider.getToolCallbacks(null);

        log.debug("Agent {} returning {} tool callbacks (including MCP)", getName(), callbacks.size());
        return callbacks;
    }

    @Override
    public ToolCallBackContext getToolCallBackContext(String toolKey) {
        if (toolCallbackProvider == null) {
            return null;
        }

        ToolCallBackContext context = toolCallbackProvider.getToolCallBackContext(toolKey);
        if (context != null) {
            return context;
        }

        return super.getToolCallBackContext(toolKey);
    }

    /**
     * Add a tool to this agent
     *
     * @param tool Tool to add
     */
    public void addTool(ToolCallBiFunctionDef<?> tool) {
        if (tool != null) {
            configuredTools.add(tool);
            if (toolCallbackProvider != null) {
                toolCallbackProvider.registerTool(tool);
            }
            log.debug("Added tool {} to agent {}", tool.getName(), getName());
        }
    }

    /**
     * Add multiple tools to this agent
     *
     * @param tools Tools to add
     */
    public void addTools(List<ToolCallBiFunctionDef<?>> tools) {
        if (tools != null) {
            for (ToolCallBiFunctionDef<?> tool : tools) {
                addTool(tool);
            }
        }
    }

    /**
     * Get configured tools
     *
     * @return List of configured tools
     */
    public List<ToolCallBiFunctionDef<?>> getConfiguredTools() {
        return new ArrayList<>(configuredTools);
    }
}
