package cn.lightr.ai.agent.session.config;

import cn.lightr.ai.agent.session.extractor.DefaultSessionMemoryExtractor;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.service.DefaultSessionMemoryService;
import cn.lightr.ai.agent.session.service.SessionMemoryService;
import cn.lightr.ai.agent.session.storage.ConversationHistoryStorage;
import cn.lightr.ai.agent.session.storage.InMemorySessionMemoryStorage;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Session Memory 自动配置
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(SessionMemoryProperties.class)
@ConditionalOnProperty(name = "light-ai.session-memory.enabled", havingValue = "true", matchIfMissing = true)
public class SessionMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SessionMemoryStorage.class)
    public SessionMemoryStorage sessionMemoryStorage(SessionMemoryProperties properties) {
        String storageType = properties.getStorageType();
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

    @Bean
    @ConditionalOnMissingBean(ConversationHistoryStorage.class)
    public ConversationHistoryStorage conversationHistoryStorage() {
        log.info("Initializing Conversation History Storage");
        return new ConversationHistoryStorage();
    }

    @Bean
    @ConditionalOnMissingBean(SessionMemoryExtractor.class)
    public SessionMemoryExtractor sessionMemoryExtractor() {
        log.info("Initializing Default Session Memory Extractor");
        return new DefaultSessionMemoryExtractor();
    }

    @Bean
    @ConditionalOnMissingBean(SessionMemoryService.class)
    public SessionMemoryService sessionMemoryService(
            SessionMemoryStorage storage,
            SessionMemoryExtractor extractor,
            SessionMemoryProperties properties) {
        log.info("Initializing Default Session Memory Service");
        return new DefaultSessionMemoryService(storage, extractor, properties);
    }
}