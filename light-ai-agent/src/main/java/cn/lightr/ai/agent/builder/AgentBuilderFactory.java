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
import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.memory.service.ChatMemoryService;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent builder factory (JManus-aligned)
 * Creates configured agent builders with all required services
 *
 * @author Lightr
 */
public class AgentBuilderFactory {

    private final LightAIClient aiClient;
    private final StreamingResponseHandler streamingResponseHandler;
    private final ConversationMemoryLimitService conversationMemoryLimitService;
    private final AgentInterruptionHelper agentInterruptionHelper;
    private final ParallelExecutionService parallelExecutionService;
    private final ToolCallbackProvider toolCallbackProvider;
    private final PlanExecutionRecorder recorder;
    private final AgentProperties properties;
    private final ChatMemoryService chatMemoryService; // 可选，用于会话历史持久化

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
     * Constructor with ChatMemoryService (for session history persistence)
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
            ChatMemoryService chatMemoryService) {

        this.aiClient = aiClient;
        this.streamingResponseHandler = streamingResponseHandler;
        this.conversationMemoryLimitService = conversationMemoryLimitService;
        this.agentInterruptionHelper = agentInterruptionHelper;
        this.parallelExecutionService = parallelExecutionService;
        this.toolCallbackProvider = toolCallbackProvider;
        this.recorder = recorder;
        this.properties = properties;
        this.chatMemoryService = chatMemoryService;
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
            chatMemoryService
        );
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
        private String sessionId; // 会话ID，用于加载历史上下文

        private final LightAIClient aiClient;
        private final StreamingResponseHandler streamingResponseHandler;
        private final ConversationMemoryLimitService conversationMemoryLimitService;
        private final AgentInterruptionHelper agentInterruptionHelper;
        private final ParallelExecutionService parallelExecutionService;
        private final ToolCallbackProvider toolCallbackProvider;
        private final PlanExecutionRecorder recorder;
        private final AgentProperties properties;
        private final ChatMemoryService chatMemoryService;

        public ConfigurableAgentBuilder(
                LightAIClient aiClient,
                StreamingResponseHandler streamingResponseHandler,
                ConversationMemoryLimitService conversationMemoryLimitService,
                AgentInterruptionHelper agentInterruptionHelper,
                ParallelExecutionService parallelExecutionService,
                ToolCallbackProvider toolCallbackProvider,
                PlanExecutionRecorder recorder,
                AgentProperties properties,
                ChatMemoryService chatMemoryService) {

            this.aiClient = aiClient;
            this.streamingResponseHandler = streamingResponseHandler;
            this.conversationMemoryLimitService = conversationMemoryLimitService;
            this.agentInterruptionHelper = agentInterruptionHelper;
            this.parallelExecutionService = parallelExecutionService;
            this.toolCallbackProvider = toolCallbackProvider;
            this.recorder = recorder;
            this.properties = properties;
            this.chatMemoryService = chatMemoryService;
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
         * Set session ID for conversation history loading
         * If ChatMemoryService is available, agent will load previous conversation history
         *
         * @param sessionId Session/conversation ID
         * @return Builder
         */
        public ConfigurableAgentBuilder sessionId(String sessionId) {
            this.sessionId = sessionId;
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

            ConfigurableDynaAgent agent = new ConfigurableDynaAgent(
                name,
                description,
                nextStepPrompt,
                tools,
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

            // Load conversation history if sessionId is provided and ChatMemoryService is available
            if (sessionId != null && chatMemoryService != null) {
                try {
                    List<Message> history = chatMemoryService.getHistory(sessionId).block();
                    if (history != null && !history.isEmpty()) {
                        agent.setAgentMessages(history);
                    }
                    agent.setConversationId(sessionId);
                } catch (Exception e) {
                    // History loading failed, continue without history
                }
            } else if (sessionId != null) {
                // Set conversationId even without ChatMemoryService
                agent.setConversationId(sessionId);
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