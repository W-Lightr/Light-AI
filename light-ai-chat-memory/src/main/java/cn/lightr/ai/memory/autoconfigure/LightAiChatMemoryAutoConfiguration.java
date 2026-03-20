package cn.lightr.ai.memory.autoconfigure;

import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.MiddlewareManager;
import cn.lightr.ai.core.middleware.StreamMiddlewareManager;
import cn.lightr.ai.memory.middleware.ChatMemoryMiddleware;
import cn.lightr.ai.memory.middleware.ChatMemoryStreamMiddleware;
import cn.lightr.ai.memory.service.ChatMemoryService;
import cn.lightr.ai.memory.service.HistoryLimiterService;
import cn.lightr.ai.memory.storage.ChatMemoryStorage;
import cn.lightr.ai.memory.storage.FileChatMemoryStorage;
import cn.lightr.ai.memory.storage.InMemoryChatMemoryStorage;
import cn.lightr.ai.memory.storage.JdbcChatMemoryStorage;
import cn.lightr.ai.memory.util.ChatMemoryHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration for Light AI Chat Memory
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(name = "lightr.ai.chat.memory.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(LightAiChatMemoryProperties.class)
public class LightAiChatMemoryAutoConfiguration {

    /**
     * Configure in-memory storage (default)
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryStorage.class)
    @ConditionalOnProperty(name = "lightr.ai.chat.memory.storage-type", havingValue = "IN_MEMORY", matchIfMissing = true)
    public ChatMemoryStorage inMemoryChatMemoryStorage() {
        log.info("Initializing in-memory chat memory storage");
        return new InMemoryChatMemoryStorage();
    }

    /**
     * Configure file-based storage
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryStorage.class)
    @ConditionalOnProperty(name = "lightr.ai.chat.memory.storage-type", havingValue = "FILE")
    public ChatMemoryStorage fileChatMemoryStorage(
        LightAiChatMemoryProperties properties,
        ObjectMapper objectMapper
    ) {
        log.info("Initializing file-based chat memory storage at: {}",
            properties.getFileStorage().getDirectory());
        return new FileChatMemoryStorage(
            properties.getFileStorage().getDirectory(),
            objectMapper
        );
    }

    /**
     * Configure JDBC storage
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryStorage.class)
    @ConditionalOnClass(name = "org.springframework.jdbc.core.JdbcTemplate")
    @ConditionalOnProperty(name = "lightr.ai.chat.memory.storage-type", havingValue = "JDBC")
    public ChatMemoryStorage jdbcChatMemoryStorage(
        @org.springframework.beans.factory.annotation.Autowired(required = false)
        org.springframework.jdbc.core.JdbcTemplate jdbcTemplate
    ) {
        if (jdbcTemplate == null) {
            log.warn("JdbcTemplate bean not found, JDBC storage will not be available");
            return null;
        }
        log.info("Initializing JDBC chat memory storage");
        return new JdbcChatMemoryStorage(jdbcTemplate);
    }

    /**
     * Configure history limiter service
     */
    @Bean
    @ConditionalOnMissingBean(HistoryLimiterService.class)
    public HistoryLimiterService historyLimiterService(LightAiChatMemoryProperties properties) {
        log.debug("Initializing history limiter service with max messages: {}, max tokens: {}",
            properties.getMaxMessages(), properties.getMaxTokens());
        return new HistoryLimiterService(properties);
    }

    /**
     * Configure chat memory service
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryService.class)
    public ChatMemoryService chatMemoryService(
        ChatMemoryStorage storage,
        HistoryLimiterService limiterService,
        LightAiChatMemoryProperties properties
    ) {
        log.info("Initializing chat memory service with storage: {}, failure mode: {}",
            properties.getStorageType(), properties.getFailureMode());
        ChatMemoryService service = new ChatMemoryService(storage, limiterService, properties);
        // Initialize helper for external access
        ChatMemoryHelper.init(service);
        return service;
    }

    /**
     * Configure chat memory middleware
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryMiddleware.class)
    public ChatMemoryMiddleware chatMemoryMiddleware(
        ChatMemoryService memoryService,
        MiddlewareManager<ChatMessage> middlewareManager
    ) {
        log.info("Registering chat memory middleware");
        ChatMemoryMiddleware middleware = new ChatMemoryMiddleware(memoryService);
        middlewareManager.use(middleware);
        return middleware;
    }

    /**
     * Configure chat memory stream middleware
     */
    @Bean
    @ConditionalOnMissingBean(ChatMemoryStreamMiddleware.class)
    public ChatMemoryStreamMiddleware chatMemoryStreamMiddleware(
        ChatMemoryService memoryService,
        StreamMiddlewareManager streamMiddlewareManager
    ) {
        log.info("Registering chat memory stream middleware");
        ChatMemoryStreamMiddleware middleware = new ChatMemoryStreamMiddleware(memoryService);
        streamMiddlewareManager.use(middleware);
        return middleware;
    }
}
