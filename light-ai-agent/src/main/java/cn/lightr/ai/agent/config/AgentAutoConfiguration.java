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
import cn.lightr.ai.agent.service.*;
import cn.lightr.ai.agent.tool.*;
import cn.lightr.ai.agent.tool.builtins.BashExecuteTool;
import cn.lightr.ai.agent.tool.builtins.ReadFileTool;
import cn.lightr.ai.agent.tool.builtins.WriteFileTool;
import cn.lightr.ai.agent.tool.builtins.ListDirectoryTool;
import cn.lightr.ai.core.client.LightAIClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent auto configuration (JManus-aligned)
 *
 * @author Lightr
 */
@Configuration
@EnableConfigurationProperties(AgentProperties.class)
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

    @Bean
    @ConditionalOnMissingBean
    public ToolCallbackProvider toolCallbackProvider() {
        ToolCallbackProvider provider = new ToolCallbackProvider();

        // Register default tools
        List<ToolCallBiFunctionDef<?>> defaultTools = getDefaultTools();
        provider.registerTools(defaultTools);

        return provider;
    }

    @Bean
    @ConditionalOnMissingBean
    public PlanExecutionRecorder planExecutionRecorder() {
        return new InMemoryPlanExecutionRecorder();
    }

    /**
     * Get default built-in tools
     */
    protected List<ToolCallBiFunctionDef<?>> getDefaultTools() {
        List<ToolCallBiFunctionDef<?>> tools = new ArrayList<>();
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();

        // Core tools
        tools.add(new TerminateTool(null, "message", mapper));
        tools.add(new ThinkTool(mapper));
        tools.add(new SystemErrorReportTool(null, mapper));

        // Bash tool (cross-platform)
        tools.add(new BashExecuteTool());

        // File system tools (JManus-aligned)
        tools.add(new ReadFileTool());
        tools.add(new WriteFileTool());
        tools.add(new ListDirectoryTool());

        return tools;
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
            AgentProperties properties) {

        return new AgentBuilderFactory(
            aiClient,
            streamingResponseHandler,
            conversationMemoryLimitService,
            agentInterruptionHelper,
            parallelExecutionService,
            toolCallbackProvider,
            planExecutionRecorder,
            properties
        );
    }
}