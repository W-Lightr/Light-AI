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
package cn.lightr.ai.agent.config;

import cn.lightr.ai.agent.builder.AgentBuilderFactory;
import cn.lightr.ai.agent.core.ToolCallbackProvider;
import cn.lightr.ai.agent.recorder.service.InMemoryPlanExecutionRecorder;
import cn.lightr.ai.agent.recorder.service.PlanExecutionRecorder;
import cn.lightr.ai.agent.session.config.SessionMemoryAutoConfiguration;
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
import cn.lightr.ai.agent.service.*;
import cn.lightr.ai.agent.tool.ToolCallBiFunctionDef;
import cn.lightr.ai.agent.tool.ToolRegistry;
import cn.lightr.ai.agent.tool.registry.DefaultToolRegistry;
import cn.lightr.ai.core.client.LightAIClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;

/**
 * Agent auto configuration (JManus-aligned)
 *
 * Loads after MCP configuration to allow MCP tool injection
 * 配置前缀：lightr.ai.agent
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration(afterName = "cn.lightr.ai.mcp.client.common.autoconfigure.McpToolCallbackAutoConfiguration")
@EnableConfigurationProperties(AgentProperties.class)
@Import(SessionMemoryAutoConfiguration.class)
public class AgentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public StreamingResponseHandler streamingResponseHandler() {
        return new StreamingResponseHandler();
    }

    @Bean
    @ConditionalOnMissingBean
    public ConversationMemoryLimitService conversationMemoryLimitService(AgentProperties properties) {
        return new ConversationMemoryLimitService(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentInterruptionHelper agentInterruptionHelper() {
        return new AgentInterruptionHelper();
    }

    @Bean
    @ConditionalOnMissingBean
    public ParallelExecutionService parallelExecutionService(AgentProperties properties) {
        return new ParallelExecutionService(properties);
    }

    /**
     * Tool Registry - central registry for all available tools (first)
     * Collects built-in, external (Spring beans), and MCP tools
     */
    @Bean
    @ConditionalOnMissingBean
    public ToolRegistry toolRegistry(
            ObjectProvider<org.springframework.ai.mcp.SyncMcpToolCallbackProvider> syncMcpProvider,
            ObjectProvider<org.springframework.ai.mcp.AsyncMcpToolCallbackProvider> asyncMcpProvider,
            ObjectProvider<ToolCallBiFunctionDef<?>> externalToolsProvider) {

        DefaultToolRegistry registry = new DefaultToolRegistry();

        // Register Sync MCP tools
        registry.setSyncMcpToolCallbackProvider(syncMcpProvider);

        // Register Async MCP tools
        registry.setAsyncMcpToolCallbackProvider(asyncMcpProvider);

        // Register external tools (custom ToolCallBiFunctionDef beans)
        List<ToolCallBiFunctionDef<?>> externalTools = externalToolsProvider.stream().toList();
        if (!externalTools.isEmpty()) {
            registry.registerExternalTools(externalTools);
            log.info("Registered {} external tool beans", externalTools.size());
        }

        log.info("ToolRegistry initialized with {} total tools", registry.getToolCount());
        return registry;
    }

    @Bean
    @ConditionalOnMissingBean
    public ToolCallbackProvider toolCallbackProvider(
            ToolRegistry toolRegistry,
            ObjectProvider<org.springframework.ai.mcp.SyncMcpToolCallbackProvider> syncMcpProvider,
            ObjectProvider<org.springframework.ai.mcp.AsyncMcpToolCallbackProvider> asyncMcpProvider) {

        ToolCallbackProvider provider = new ToolCallbackProvider(toolRegistry);

        // Configure Sync MCP if available
        org.springframework.ai.mcp.SyncMcpToolCallbackProvider syncMcp = syncMcpProvider.getIfAvailable();
        if (syncMcp != null) {
            provider.setSyncMcpToolCallbackProvider(syncMcp);
            log.info("Sync MCP tools integrated into ToolCallbackProvider");
        }

        // Configure Async MCP if available
        org.springframework.ai.mcp.AsyncMcpToolCallbackProvider asyncMcp = asyncMcpProvider.getIfAvailable();
        if (asyncMcp != null) {
            provider.setAsyncMcpToolCallbackProvider(asyncMcp);
            log.info("Async MCP tools integrated into ToolCallbackProvider");
        }

        return provider;
    }

    @Bean
    @ConditionalOnMissingBean
    public PlanExecutionRecorder planExecutionRecorder() {
        return new InMemoryPlanExecutionRecorder();
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentBuilderFactory agentBuilderFactory(
            LightAIClient aiClient,
            StreamingResponseHandler streamingResponseHandler,
            ConversationMemoryLimitService conversationMemoryLimitService,
            AgentInterruptionHelper agentInterruptionHelper,
            ParallelExecutionService parallelExecutionService,
            ToolCallbackProvider toolCallbackProvider,
            PlanExecutionRecorder planExecutionRecorder,
            AgentProperties properties,
            ToolRegistry toolRegistry,
            ObjectProvider<SessionMemoryService> sessionMemoryServiceProvider,
            ObjectProvider<ConversationHistoryStorage> conversationHistoryStorageProvider) {

        SessionMemoryService sessionMemoryService = sessionMemoryServiceProvider.getIfAvailable();
        if (sessionMemoryService != null) {
            log.info("AgentBuilderFactory created with SessionMemoryService integration");
        }

        ConversationHistoryStorage conversationHistoryStorage = conversationHistoryStorageProvider.getIfAvailable();
        if (conversationHistoryStorage != null) {
            log.info("AgentBuilderFactory created with ConversationHistoryStorage integration");
        }

        return new AgentBuilderFactory(
            aiClient,
            streamingResponseHandler,
            conversationMemoryLimitService,
            agentInterruptionHelper,
            parallelExecutionService,
            toolCallbackProvider,
            planExecutionRecorder,
            properties,
            sessionMemoryService,
            conversationHistoryStorage,
            toolRegistry
        );
    }
}