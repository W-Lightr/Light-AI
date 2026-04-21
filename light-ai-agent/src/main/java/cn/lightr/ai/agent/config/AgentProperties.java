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

import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Agent configuration properties (JManus-aligned)
 *
 * 配置前缀：lightr.ai.agent
 * 包含 session-memory 子配置
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai.agent")
public class AgentProperties {

    /**
     * Maximum execution steps (default: 20)
     */
    private int maxSteps = 20;

    /**
     * Maximum retry attempts (default: 3)
     */
    private int maxRetries = 3;

    /**
     * Enable debug detail mode
     */
    private boolean debugDetail = false;

    /**
     * Enable parallel tool calls
     */
    private boolean parallelToolCalls = true;

    /**
     * Memory limit in tokens
     */
    private int memoryLimitTokens = 8000;

    /**
     * Memory compression threshold (ratio, e.g., 0.7 = 70%)
     */
    private double memoryCompressionThreshold = 0.7;

    /**
     * Memory retention ratio after compression
     */
    private double memoryRetentionRatio = 0.3;

    /**
     * Default model name
     */
    private String defaultModel;

    /**
     * Default temperature
     */
    private Double defaultTemperature;

    /**
     * Default max output tokens
     */
    private Integer defaultMaxTokens;

    /**
     * Default provider ID
     */
    private String defaultProviderId;

    /**
     * Tool execution timeout in milliseconds
     */
    private long toolExecutionTimeoutMs = 60000;

    /**
     * Enable streaming response
     */
    private boolean streamingEnabled = true;

    /**
     * Session Memory 配置（嵌套）
     * 配置前缀：lightr.ai.agent.session-memory
     */
    @NestedConfigurationProperty
    private SessionMemoryProperties sessionMemory = new SessionMemoryProperties();
}