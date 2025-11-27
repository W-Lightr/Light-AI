package cn.lightr.ai.autoconfigure;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Light AI Starter 配置属性
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai")
public class LightAiProperties {

    /**
     * 是否启用Light AI
     */
    private boolean enabled = true;

    /**
     * 配置相关属性
     */
    private Config config = new Config();

    /**
     * 日志相关属性
     */
    private Logging logging = new Logging();

    /**
     * 重试相关属性
     */
    private Retry retry = new Retry();

    /**
     * 请求日志记录器配置
     */
    private RequestLogger requestLogger = new RequestLogger();

    /**
     * Provider配置映射（YAML配置源）
     * 键为providerId，值为Provider配置
     */
    private Map<String, ProviderProperties> providers = new HashMap<>();

    /**
     * 配置类
     */
    @Data
    public static class Config {

        /**
         * 配置源类型
         * 支持: json, database, nacos
         */
        private String source = "json";

        /**
         * JSON配置文件路径
         * 支持: classpath:, file:
         */
        private String file = "classpath:ai-providers.json";

        /**
         * 是否在启动时自动初始化Provider
         */
        private boolean autoInit = true;
    }

    /**
     * 日志配置类
     */
    @Data
    public static class Logging {

        /**
         * 是否启用日志中间件
         */
        private boolean enabled = true;

        /**
         * 是否打印详细请求信息
         */
        private boolean logRequestDetails = true;

        /**
         * 是否打印详细响应信息
         */
        private boolean logResponseDetails = true;

        /**
         * 内容最大长度（超过则截断）
         */
        private int maxContentLength = 500;
    }

    /**
     * 重试配置类
     */
    @Data
    public static class Retry {

        /**
         * 是否启用重试中间件
         */
        private boolean enabled = true;

        /**
         * 最大重试次数
         */
        private int maxAttempts = 3;

        /**
         * 初始退避时间（秒）
         */
        private long initialBackoffSeconds = 2;

        /**
         * 最大退避时间（秒）
         */
        private long maxBackoffSeconds = 10;

        /**
         * 是否只重试临时性错误（如503）
         * true: 只重试TransientAiException
         * false: 重试所有错误
         */
        private boolean onlyRetryTransient = true;

        /**
         * 是否禁用Spring AI的默认重试机制
         */
        private boolean disableSpringAiRetry = true;
    }

    /**
     * 请求日志记录器配置类
     */
    @Data
    public static class RequestLogger {

        /**
         * 是否启用请求日志记录器
         * 用户需要实现 AIRequestLogger 或 AIRequestLogger.Simple 接口
         */
        private boolean enabled = false;
    }

    /**
     * Provider配置属性（用于YAML配置）
     */
    @Data
    public static class ProviderProperties {

        /**
         * Provider类型 (openai, zhipuai, deepseek, moonshot等)
         */
        private String type;

        /**
         * Provider显示名称
         */
        private String name;

        /**
         * API基础URL
         */
        private String baseUrl;

        /**
         * 自定义completions路径
         */
        private String completionsPath;

        /**
         * API Key
         */
        private String apiKey;

        /**
         * 默认模型
         */
        private String model;

        /**
         * 是否启用
         */
        private Boolean enabled = true;

        /**
         * 自定义请求头
         */
        private Map<String, String> headers = new HashMap<>();

        /**
         * 额外配置参数（temperature, maxTokens等）
         */
        private Map<String, Object> extraArg = new HashMap<>();

        /**
         * 模型额外配置参数
         */
        private Map<String, Object> extraBody = new HashMap<>();

        /**
         * 超时时间(毫秒)
         */
        private Integer timeout = 60000;

        /**
         * 最大重试次数
         */
        private Integer maxRetries = 3;

        /**
         * 是否支持流式响应
         */
        private Boolean stream = true;

        /**
         * 引擎类型 (spring-ai, custom)
         */
        private String engineType = "spring-ai";
    }
}
