package cn.lightr.ai.memory.autoconfigure;

import cn.lightr.ai.memory.storage.ChatMemoryStorage;
import cn.lightr.ai.memory.storage.RedisChatMemoryStorage;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;

/**
 * Redis storage auto-configuration
 * Separated to avoid ClassNotFoundException when Redis is not on classpath
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@ConditionalOnClass(RedisTemplate.class)
@ConditionalOnProperty(name = "lightr.ai.chat.memory.storage-type", havingValue = "REDIS")
public class RedisChatMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ChatMemoryStorage.class)
    public ChatMemoryStorage redisChatMemoryStorage(
        RedisTemplate<String, String> redisTemplate,
        ObjectMapper objectMapper
    ) {
        log.info("Initializing Redis chat memory storage");
        return new RedisChatMemoryStorage(redisTemplate, objectMapper);
    }
}
