package cn.lightr.ai.memory.autoconfigure;

import cn.lightr.ai.memory.storage.ChatMemoryStorage;
import cn.lightr.ai.memory.storage.JdbcChatMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * JDBC storage auto-configuration
 * Separated to avoid ClassNotFoundException when JDBC is not on classpath
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@ConditionalOnClass(JdbcTemplate.class)
@ConditionalOnProperty(name = "lightr.ai.chat.memory.storage-type", havingValue = "JDBC")
public class JdbcChatMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ChatMemoryStorage.class)
    public ChatMemoryStorage jdbcChatMemoryStorage(JdbcTemplate jdbcTemplate) {
        if (jdbcTemplate == null) {
            log.warn("JdbcTemplate bean not found, JDBC storage will not be available");
            return null;
        }
        log.info("Initializing JDBC chat memory storage");
        return new JdbcChatMemoryStorage(jdbcTemplate);
    }
}