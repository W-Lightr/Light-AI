package cn.lightr.ai.memory.autoconfigure;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Light AI Chat Memory configuration properties
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai.chat.memory")
public class LightAiChatMemoryProperties {

    /**
     * Enable chat memory feature
     */
    private boolean enabled = true;

    /**
     * Storage backend type
     * Supported: in-memory, file, jdbc, redis
     */
    private StorageType storageType = StorageType.IN_MEMORY;

    /**
     * Maximum number of messages to keep in history
     */
    private int maxMessages = 100;

    /**
     * Maximum tokens to keep in history (0 = unlimited)
     */
    private int maxTokens = 4000;

    /**
     * History retention strategy
     */
    private RetentionStrategy strategy = RetentionStrategy.KEEP_RECENT;

    /**
     * Failure degradation mode
     */
    private FailureMode failureMode = FailureMode.FAIL_SILENT;

    /**
     * File storage configuration
     */
    private FileStorage fileStorage = new FileStorage();

    /**
     * Concurrency control configuration
     */
    private ConcurrencyControl concurrencyControl = new ConcurrencyControl();

    /**
     * Storage backend types
     */
    public enum StorageType {
        IN_MEMORY,
        FILE,
        JDBC,
        REDIS
    }

    /**
     * History retention strategies
     */
    public enum RetentionStrategy {
        /**
         * Keep most recent N messages
         */
        KEEP_RECENT,

        /**
         * Keep system messages + most recent N user/assistant messages
         */
        KEEP_SYSTEM_AND_RECENT
    }

    /**
     * Failure degradation modes
     */
    public enum FailureMode {
        /**
         * Throw exception on storage failure
         */
        FAIL_FAST,

        /**
         * Log error but continue processing
         */
        FAIL_SILENT,

        /**
         * Fallback to in-memory storage on failure
         */
        FALLBACK_MEMORY
    }

    /**
     * File storage configuration
     */
    @Data
    public static class FileStorage {
        /**
         * Directory to store conversation files
         */
        private String directory = "./chat-memory";

        /**
         * File format (json)
         */
        private String format = "json";
    }

    /**
     * Concurrency control configuration
     */
    @Data
    public static class ConcurrencyControl {
        /**
         * Enable concurrency control (requires Redis)
         */
        private boolean enabled = false;

        /**
         * Lock timeout duration
         */
        private Duration lockTimeout = Duration.ofSeconds(30);

        /**
         * Lock key prefix
         */
        private String lockKeyPrefix = "chat:memory:lock:";
    }
}
