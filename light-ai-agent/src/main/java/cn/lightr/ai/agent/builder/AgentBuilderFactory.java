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
package cn.lightr.ai.agent.builder;

import cn.lightr.ai.agent.config.AgentProperties;
import cn.lightr.ai.agent.core.ConfigurableDynaAgent;
import cn.lightr.ai.agent.core.ToolCallbackProvider;
import cn.lightr.ai.agent.recorder.service.PlanExecutionRecorder;
import cn.lightr.ai.agent.service.*;
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.agent.tool.builtins.ReadFileTool;
import cn.lightr.ai.agent.tool.builtins.WriteFileTool;
import cn.lightr.ai.agent.tool.builtins.ListDirectoryTool;
import cn.lightr.ai.core.client.LightAIClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent builder factory (JManus-aligned)
 * Creates configured agent builders with all required services
 *
 * @author Lightr
 */
@Slf4j
public class AgentBuilderFactory {

    private final LightAIClient aiClient;
    private final StreamingResponseHandler streamingResponseHandler;
    private final ConversationMemoryLimitService conversationMemoryLimitService;
    private final AgentInterruptionHelper agentInterruptionHelper;
    private final ParallelExecutionService parallelExecutionService;
    private final ToolCallbackProvider toolCallbackProvider;
    private final PlanExecutionRecorder recorder;
    private final AgentProperties properties;
    private final SessionMemoryService sessionMemoryService;
    private final ConversationHistoryStorage conversationHistoryStorage; // 对话历史存储

    /**
     * Constructor
     */
    public AgentBuilderFactory(
            LightAIClient aiClient,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService,
            ToolCallbackProvider toolCallbackProvider,
            PlanExecutionRecorder recorder,
            AgentProperties properties) {
        this(aiClient, streamingResponseHandler, conversationMemoryLimitService,
             agentInterruptionHelper, parallelExecutionService, toolCallbackProvider,
             recorder, properties, null);
    }

    /**
     * Constructor with SessionMemoryService
     */
    public AgentBuilderFactory(
            LightAIClient aiClient,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService,
            ToolCallbackProvider toolCallbackProvider,
            PlanExecutionRecorder recorder,
            AgentProperties properties,
            SessionMemoryService sessionMemoryService) {
        this(aiClient, streamingResponseHandler, conversationMemoryLimitService,
             agentInterruptionHelper, parallelExecutionService, toolCallbackProvider,
             recorder, properties, sessionMemoryService, null);
    }

    /**
     * Constructor with SessionMemoryService and ConversationHistoryStorage
     */
    public AgentBuilderFactory(
            LightAIClient aiClient,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService,
            ToolCallbackProvider toolCallbackProvider,
            PlanExecutionRecorder recorder,
            AgentProperties properties,
            SessionMemoryService sessionMemoryService,
            ConversationHistoryStorage conversationHistoryStorage) {

        this.aiClient = aiClient;
        this.streamingResponseHandler = streamingResponseHandler;
        this.conversationMemoryLimitService = conversationMemoryLimitService;
        this.agentInterruptionHelper = agentInterruptionHelper;
        this.parallelExecutionService = parallelExecutionService;
        this.toolCallbackProvider = toolCallbackProvider;
        this.recorder = recorder;
        this.properties = properties;
        this.sessionMemoryService = sessionMemoryService;
        this.conversationHistoryStorage = conversationHistoryStorage;
    }

    /**
     * Create a new configurable agent builder
     *
     * @return Configurable agent builder
     */
    public ConfigurableAgentBuilder createConfigurableBuilder() {
        return new ConfigurableAgentBuilder(
            aiClient,
            streamingResponseHandler,
            conversationMemoryLimitService,
            agentInterruptionHelper,
            parallelExecutionService,
            toolCallbackProvider,
            recorder,
            properties,
            sessionMemoryService,
            conversationHistoryStorage
        );
    }

    /**
     * Get default built-in tools (static for inner class access)
     * Used when no tools are configured
     */
    protected static List<ToolCallBiFunctionDef<?>> getDefaultTools() {
        List<ToolCallBiFunctionDef<?>> tools = new ArrayList<>();
        tools.add(new ReadFileTool());
        tools.add(new WriteFileTool());
        tools.add(new ListDirectoryTool());
        return tools;
    }

    /**
     * Create a quick agent with default settings
     *
     * @param name Agent name
     * @param description Agent description
     * @return Configurable agent
     */
    public ConfigurableDynaAgent createQuickAgent(String name, String description) {
        return createConfigurableBuilder()
            .name(name)
            .description(description)
            .providerId(properties.getDefaultProviderId())
            .model(properties.getDefaultModel())
            .build();
    }

    /**
     * Create an agent with specific tools
     *
     * @param name Agent name
     * @param description Agent description
     * @param tools Tools to use
     * @return Configurable agent
     */
    public ConfigurableDynaAgent createAgentWithTools(
            String name,
            String description,
            List<ToolCallBiFunctionDef<?>> tools) {

        return createConfigurableBuilder()
            .name(name)
            .description(description)
            .tools(tools)
            .providerId(properties.getDefaultProviderId())
            .model(properties.getDefaultModel())
            .build();
    }

    /**
     * Configurable Agent Builder
     */
    @Slf4j
    public static class ConfigurableAgentBuilder {

        private String name = "DefaultAgent";
        private String description = "A configurable agent";
        private String nextStepPrompt = "Please continue with the task.";
        private String providerId;
        private String model;
        private Double temperature;
        private Integer maxTokens;
        private int maxSteps = 20;
        private final List<ToolCallBiFunctionDef<?>> tools = new ArrayList<>();
        private List<String> toolKeys;
        private String sessionId;
        private List<Message> history; // Conversation history from previous requests

        private final LightAIClient aiClient;
        private final StreamingResponseHandler streamingResponseHandler;
        private final ConversationMemoryLimitService conversationMemoryLimitService;
        private final AgentInterruptionHelper agentInterruptionHelper;
        private final ParallelExecutionService parallelExecutionService;
        private final ToolCallbackProvider toolCallbackProvider;
        private final PlanExecutionRecorder recorder;
        private final AgentProperties properties;
        private final SessionMemoryService sessionMemoryService;
        private final ConversationHistoryStorage conversationHistoryStorage;

        public ConfigurableAgentBuilder(
                LightAIClient aiClient,
                StreamingResponseHandler streamingResponseHandler,
                ConversationMemoryLimitService conversationMemoryLimitService,
                AgentInterruptionHelper agentInterruptionHelper,
                ParallelExecutionService parallelExecutionService,
                ToolCallbackProvider toolCallbackProvider,
                PlanExecutionRecorder recorder,
                AgentProperties properties,
                SessionMemoryService sessionMemoryService,
                ConversationHistoryStorage conversationHistoryStorage) {

            this.aiClient = aiClient;
            this.streamingResponseHandler = streamingResponseHandler;
            this.conversationMemoryLimitService = conversationMemoryLimitService;
            this.agentInterruptionHelper = agentInterruptionHelper;
            this.parallelExecutionService = parallelExecutionService;
            this.toolCallbackProvider = toolCallbackProvider;
            this.recorder = recorder;
            this.properties = properties;
            this.sessionMemoryService = sessionMemoryService;
            this.conversationHistoryStorage = conversationHistoryStorage;
        }

        public ConfigurableAgentBuilder name(String name) {
            this.name = name;
            return this;
        }

        public ConfigurableAgentBuilder description(String description) {
            this.description = description;
            return this;
        }

        public ConfigurableAgentBuilder nextStepPrompt(String nextStepPrompt) {
            this.nextStepPrompt = nextStepPrompt;
            return this;
        }

        public ConfigurableAgentBuilder providerId(String providerId) {
            this.providerId = providerId;
            return this;
        }

        public ConfigurableAgentBuilder model(String model) {
            this.model = model;
            return this;
        }

        public ConfigurableAgentBuilder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public ConfigurableAgentBuilder maxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
            return this;
        }

        public ConfigurableAgentBuilder maxSteps(int maxSteps) {
            this.maxSteps = maxSteps;
            return this;
        }

        public ConfigurableAgentBuilder tool(ToolCallBiFunctionDef<?> tool) {
            this.tools.add(tool);
            return this;
        }

        public ConfigurableAgentBuilder tools(List<ToolCallBiFunctionDef<?>> tools) {
            this.tools.addAll(tools);
            return this;
        }

        public ConfigurableAgentBuilder toolKeys(List<String> toolKeys) {
            this.toolKeys = toolKeys;
            return this;
        }

        /**
         * Set session ID for Session Memory
         *
         * @param sessionId Session/conversation ID
         * @return Builder
         */
        public ConfigurableAgentBuilder sessionId(String sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        /**
         * Set conversation history from previous requests
         * This is critical for maintaining context across multiple requests
         *
         * @param history List of messages from previous conversation (user, assistant, tool results)
         * @return Builder
         */
        public ConfigurableAgentBuilder history(List<Message> history) {
            this.history = history;
            return this;
        }

        public ConfigurableDynaAgent build() {
            validate();

            // Create properties with current settings
            AgentProperties agentProps = new AgentProperties();
            agentProps.setMaxSteps(maxSteps);
            agentProps.setDefaultModel(model != null ? model : properties.getDefaultModel());
            agentProps.setDefaultTemperature(temperature != null ? temperature : properties.getDefaultTemperature());
            agentProps.setDefaultMaxTokens(maxTokens != null ? maxTokens : properties.getDefaultMaxTokens());
            agentProps.setDebugDetail(properties.isDebugDetail());
            agentProps.setParallelToolCalls(properties.isParallelToolCalls());
            agentProps.setMemoryLimitTokens(properties.getMemoryLimitTokens());
            agentProps.setMemoryCompressionThreshold(properties.getMemoryCompressionThreshold());
            agentProps.setMemoryRetentionRatio(properties.getMemoryRetentionRatio());

            String effectiveProviderId = providerId != null ? providerId : properties.getDefaultProviderId();

            // 确定最终工具列表：如果用户配置了工具则使用用户配置的，否则使用默认工具
            List<ToolCallBiFunctionDef<?>> finalTools = new ArrayList<>();
            if (tools.isEmpty()) {
                // 用户没有配置工具，使用默认工具
                finalTools.addAll(getDefaultTools());
                log.info("No tools configured, using default tools (ReadFile, WriteFile, ListDirectory)");
            } else {
                // 用户配置了工具，使用用户配置的工具
                finalTools.addAll(tools);
                log.info("Using {} user-configured tools", tools.size());
            }

            ConfigurableDynaAgent agent = new ConfigurableDynaAgent(
                name,
                description,
                nextStepPrompt,
                finalTools,
                agentProps,
                aiClient,
                effectiveProviderId,
                streamingResponseHandler,
                conversationMemoryLimitService,
                agentInterruptionHelper,
                parallelExecutionService
            );

            // Set ToolCallbackProvider first (contains MCP tools from Spring injection)
            agent.setToolCallbackProvider(toolCallbackProvider);

            // Re-initialize to merge configured tools with MCP tools
            agent.initializeToolProvider();

            // Set recorder for execution tracking
            if (recorder != null) {
                agent.setRecorder(recorder);
            }

            // Set conversation ID - use sessionId or fallback to planId (set later during run)
            if (sessionId != null) {
                agent.setConversationId(sessionId);
            }

            // Set Session Memory Service if available
            // Note: Session Memory will be loaded in DynamicAgent on first request
            // sessionId will be set to planId as fallback if not provided
            if (sessionMemoryService != null) {
                agent.setSessionMemoryService(sessionMemoryService);
                if (sessionId != null) {
                    agent.setSessionId(sessionId);
                    log.debug("Session memory service configured for sessionId: {}", sessionId);
                } else {
                    log.debug("Session memory service configured (sessionId will use planId fallback)");
                }
            }

            // Set Conversation History Storage for auto-saving history on task completion
            if (conversationHistoryStorage != null) {
                agent.setConversationHistoryStorage(conversationHistoryStorage);
                log.debug("Conversation history storage configured");
            }

            // CRITICAL: Set conversation history from previous requests
            // Priority: 1. Manually provided history  2. Auto-loaded from storage (using sessionId)
            // Note: If sessionId is null, history will be loaded during think() using planId fallback
            if (history != null && !history.isEmpty()) {
                // Manually provided history
                agent.setAgentMessages(history);
                log.info("Loaded {} messages from manually provided conversation history", history.size());
            } else if (conversationHistoryStorage != null && sessionId != null) {
                // Auto-load from storage (only if sessionId is explicitly set)
                try {
                    List<Message> savedHistory = conversationHistoryStorage.get(sessionId).block();
                    if (savedHistory != null && !savedHistory.isEmpty()) {
                        agent.setAgentMessages(savedHistory);
                        log.info("Auto-loaded {} messages from ConversationHistoryStorage for sessionId: {}",
                            savedHistory.size(), sessionId);
                    }
                } catch (Exception e) {
                    log.debug("No saved conversation history for sessionId: {}", sessionId);
                }
            }

            return agent;
        }

        private void validate() {
            if (aiClient == null) {
                throw new IllegalStateException("AI Client is required");
            }
            if ((providerId == null || providerId.isEmpty()) &&
                (properties.getDefaultProviderId() == null || properties.getDefaultProviderId().isEmpty())) {
                throw new IllegalStateException("Provider ID is required");
            }
        }
    }
}