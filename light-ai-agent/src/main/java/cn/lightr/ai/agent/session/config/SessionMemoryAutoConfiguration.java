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
package cn.lightr.ai.agent.session.config;

import cn.lightr.ai.agent.config.AgentProperties;
import cn.lightr.ai.agent.session.extractor.LLMSessionMemoryExtractor;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.service.DefaultSessionMemoryService;
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
import cn.lightr.ai.agent.session.storage.InMemorySessionMemoryStorage;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import cn.lightr.ai.core.client.LightAIClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Session Memory 自动配置
 *
 * 配置前缀：lightr.ai.agent.session-memory
 * 作为 AgentProperties 的嵌套配置
 *
 * 参考 Claude Code 的设计：
 * - 提取时使用 LLM（需要 LightAIClient）
 * - 压缩时直接使用已提取内容
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(name = "lightr.ai.agent.session-memory.enabled", havingValue = "true", matchIfMissing = true)
public class SessionMemoryAutoConfiguration {

    /**
     * Session Memory Storage（不依赖 Extractor）
     */
    @Bean
    @ConditionalOnMissingBean(SessionMemoryStorage.class)
    public SessionMemoryStorage sessionMemoryStorage(AgentProperties properties) {
        SessionMemoryProperties sessionMemory = properties.getSessionMemory();
        String storageType = sessionMemory.getStorageType();
        log.info("Initializing Session Memory storage: {}", storageType);

        switch (storageType.toUpperCase()) {
            case "IN_MEMORY":
                return new InMemorySessionMemoryStorage();
            case "FILE":
                // TODO: 实现 FileSessionMemoryStorage
                log.warn("FILE storage not implemented, falling back to IN_MEMORY");
                return new InMemorySessionMemoryStorage();
            default:
                log.warn("Unknown storage type: {}, falling back to IN_MEMORY", storageType);
                return new InMemorySessionMemoryStorage();
        }
    }

    /**
     * Conversation History Storage（独立模块）
     */
    @Bean
    @ConditionalOnMissingBean(ConversationHistoryStorage.class)
    public ConversationHistoryStorage conversationHistoryStorage() {
        log.info("Initializing Conversation History Storage");
        return new ConversationHistoryStorage();
    }

    /**
     * LLM Session Memory Extractor
     * 需要 LightAIClient 才能使用 LLM 提取
     */
    @Bean
    @ConditionalOnBean(LightAIClient.class)
    @ConditionalOnMissingBean(SessionMemoryExtractor.class)
    public SessionMemoryExtractor llmSessionMemoryExtractor(
            LightAIClient aiClient,
            AgentProperties properties) {

        SessionMemoryProperties sessionMemory = properties.getSessionMemory();
        String providerId = properties.getDefaultProviderId();
        String model = properties.getDefaultModel();

        log.info("Initializing LLM Session Memory Extractor (providerId: {}, model: {})",
            providerId, model);

        return new LLMSessionMemoryExtractor(
            aiClient,
            providerId,
            model,
            sessionMemory.getMaxSectionTokens(),
            sessionMemory.getMaxTotalTokens()
        );
    }

    /**
     * Session Memory Service
     * 需要 SessionMemoryExtractor 才能完整工作
     */
    @Bean
    @ConditionalOnBean(SessionMemoryExtractor.class)
    @ConditionalOnMissingBean(SessionMemoryService.class)
    public SessionMemoryService sessionMemoryService(
            SessionMemoryStorage storage,
            SessionMemoryExtractor extractor,
            AgentProperties properties) {
        log.info("Initializing Default Session Memory Service with LLM extractor");
        return new DefaultSessionMemoryService(storage, extractor, properties.getSessionMemory());
    }
}
