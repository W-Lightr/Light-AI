package cn.lightr.ai.core.autoconfigure;

import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.config.source.JsonConfigSource;
import cn.lightr.ai.core.config.source.ProviderConfigSource;
import cn.lightr.ai.core.config.source.YamlConfigSource;
import cn.lightr.ai.core.engine.AIEngineFactory;
import cn.lightr.ai.core.engine.AIEngineRegistry;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.logger.AIRequestLogger;
import cn.lightr.ai.core.middleware.MiddlewareManager;
import cn.lightr.ai.core.middleware.StreamMiddlewareManager;
import cn.lightr.ai.core.middleware.builtin.RequestLoggerMiddleware;
import cn.lightr.ai.core.middleware.builtin.RetryBoundaryMiddleware;
import cn.lightr.ai.core.middleware.builtin.RetryMiddleware;
import cn.lightr.ai.core.middleware.builtin.UnifiedLoggingMiddleware;
import cn.lightr.ai.core.provider.DynamicProviderManager;
import cn.lightr.ai.core.provider.ProviderFactory;
import cn.lightr.ai.core.provider.ProviderRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;

import java.time.Duration;
import java.util.List;

/**
 * Light AI Starter 自动配置类
 *
 * @author Lightr
 */
@Slf4j
@AutoConfiguration
@ConditionalOnClass(LightAIClient.class)
@ConditionalOnProperty(name = "lightr.ai.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(LightAiProperties.class)
public class LightAiAutoConfiguration {

    /**
     * 提供 Jackson 2 ObjectMapper 回退 Bean。
     *
     * <p>Spring Boot 4.0 默认提供 Jackson 3（tools.jackson），不再自动注册
     * {@code com.fasterxml.jackson.databind.ObjectMapper}（Jackson 2）。
     * 本工程 {@link JsonConfigSource} 等仍基于 Jackson 2 解析，故在此兜底；
     * 若使用者自行注入 Jackson 2 ObjectMapper，{@link ConditionalOnMissingBean}
     * 保证不冲突。Jackson 2 由 Anthropic / OpenAI 官方 SDK 传递引入，稳定存在。</p>
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "com.fasterxml.jackson.databind.ObjectMapper")
    public ObjectMapper objectMapper() {
        log.debug("Initializing fallback Jackson 2 ObjectMapper (Spring Boot 4 no longer provides it by default)");
        return new ObjectMapper();
    }

    /**
     * 配置 ProviderRegistry
     */
    @Bean
    @ConditionalOnMissingBean
    public ProviderRegistry providerRegistry() {
        log.debug("Initializing ProviderRegistry");
        return new ProviderRegistry();
    }

    /**
     * 配置 AIEngineRegistry
     */
    @Bean
    @ConditionalOnMissingBean
    public AIEngineRegistry aiEngineRegistry() {
        log.debug("Initializing AIEngineRegistry");
        return new AIEngineRegistry();
    }

    /**
     * 配置 AIEngineFactory
     */
    @Bean
    @ConditionalOnMissingBean
    public AIEngineFactory aiEngineFactory(LightAiProperties properties) {
        log.debug("Initializing AIEngineFactory");
        return new AIEngineFactory();
    }

    /**
     * 配置 ProviderFactory
     */
    @Bean
    @ConditionalOnMissingBean
    public ProviderFactory providerFactory(AIEngineFactory aiEngineFactory,
                                          AIEngineRegistry aiEngineRegistry,
                                          ProviderRegistry providerRegistry) {
        log.debug("Initializing ProviderFactory");
        return new ProviderFactory(aiEngineFactory, aiEngineRegistry, providerRegistry);
    }

    /**
     * 配置 YamlConfigSource
     * 从application.yml的lightr.ai.providers读取配置
     * 优先级高于JsonConfigSource
     */
    @Bean
    @ConditionalOnMissingBean(name = "yamlConfigSource")
    public YamlConfigSource yamlConfigSource(LightAiProperties properties) {
        log.debug("Initializing YamlConfigSource");
        return new YamlConfigSource(properties);
    }

    /**
     * 配置 JsonConfigSource
     * 默认的配置源实现
     */
    @Bean
    @ConditionalOnMissingBean(name = "jsonConfigSource")
    @ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "json", matchIfMissing = true)
    public JsonConfigSource jsonConfigSource(ObjectMapper objectMapper,
                                            ResourceLoader resourceLoader,
                                            LightAiProperties properties) {
        log.debug("Initializing JsonConfigSource with file: {}", properties.getConfig().getFile());
        return new JsonConfigSource(objectMapper, resourceLoader, properties.getConfig().getFile());
    }

    /**
     * 配置 DynamicProviderManager
     */
    @Bean
    @ConditionalOnMissingBean
    public DynamicProviderManager dynamicProviderManager(List<ProviderConfigSource> configSources,
                                                         ProviderFactory providerFactory,
                                                         ProviderRegistry providerRegistry) {
        log.debug("Initializing DynamicProviderManager with {} config sources", configSources.size());
        // DynamicProviderManager 实现了 ApplicationRunner 接口
        // Spring Boot 会在应用启动完成后自动调用 run() 方法来初始化 Providers
        return new DynamicProviderManager(configSources, providerFactory, providerRegistry);
    }

    /**
     * 配置统一日志中间件
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "lightr.ai.logging.enabled", havingValue = "true", matchIfMissing = false)
    public UnifiedLoggingMiddleware unifiedLoggingMiddleware(LightAiProperties properties) {
        log.debug("Initializing UnifiedLoggingMiddleware");
        LightAiProperties.Logging loggingConfig = properties.getLogging();
        return new UnifiedLoggingMiddleware(
                loggingConfig.isLogRequestDetails(),
                loggingConfig.isLogResponseDetails(),
                loggingConfig.getMaxContentLength()
        );
    }

    /**
     * 配置 RequestLoggerMiddleware
     * 支持两种方式：
     * 1. 用户实现 AIRequestLogger 接口（完整版，需要实现两个方法）
     * 2. 用户实现 AIRequestLogger.Simple 接口（简化版，只需实现一个方法）
     */
    @Bean
    @ConditionalOnMissingBean(name = "requestLoggerMiddleware")
    @ConditionalOnProperty(name = "lightr.ai.request-logger.enabled", havingValue = "true", matchIfMissing = false)
    public RequestLoggerMiddleware requestLoggerMiddleware(
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            AIRequestLogger aiRequestLogger,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            AIRequestLogger.Simple simpleLogger) {

        // 优先使用完整版接口
        if (aiRequestLogger != null) {
            log.debug("Initializing RequestLoggerMiddleware with AIRequestLogger: {}",
                    aiRequestLogger.getClass().getSimpleName());
            return new RequestLoggerMiddleware(aiRequestLogger);
        }

        // 如果没有完整版，使用简化版
        if (simpleLogger != null) {
            log.debug("Initializing RequestLoggerMiddleware with AIRequestLogger.Simple: {}",
                    simpleLogger.getClass().getSimpleName());
            return new RequestLoggerMiddleware(simpleLogger);
        }

        // 如果都没有提供，记录警告
        log.error("Neither AIRequestLogger nor AIRequestLogger.Simple is provided, RequestLoggerMiddleware will not be registered");
        return null;
    }

    /**
     * 配置 RetryBoundaryMiddleware
     * 这是一个空中间件，用于在 RetryMiddleware 和 RequestLoggerMiddleware 之间建立边界
     */
    @Bean
    @ConditionalOnMissingBean
    public RetryBoundaryMiddleware retryBoundaryMiddleware() {
        log.debug("Initializing RetryBoundaryMiddleware");
        return new RetryBoundaryMiddleware();
    }

    /**
     * 配置 RetryMiddleware
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "lightr.ai.retry.enabled", havingValue = "true", matchIfMissing = true)
    public RetryMiddleware<ChatMessage> retryMiddleware(LightAiProperties properties) {
        log.debug("Initializing RetryMiddleware");
        LightAiProperties.Retry retryConfig = properties.getRetry();

        RetryMiddleware<ChatMessage> middleware = new RetryMiddleware<>(
                retryConfig.getMaxAttempts(),
                Duration.ofSeconds(retryConfig.getInitialBackoffSeconds()),
                Duration.ofSeconds(retryConfig.getMaxBackoffSeconds())
        );

        if (retryConfig.isDisableSpringAiRetry()) {
            log.debug("Use Light AI的RetryMiddleware");
        }

        return middleware;
    }

    /**
     * 配置 MiddlewareManager
     */
    @Bean
    @ConditionalOnMissingBean
    public MiddlewareManager<ChatMessage> middlewareManager(
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            UnifiedLoggingMiddleware loggingMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RetryMiddleware<ChatMessage> retryMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RetryBoundaryMiddleware retryBoundaryMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RequestLoggerMiddleware requestLoggerMiddleware) {
        log.debug("Initializing MiddlewareManager");
        MiddlewareManager<ChatMessage> manager = new MiddlewareManager<>();
        if (requestLoggerMiddleware != null) {
            manager.use(requestLoggerMiddleware);
            log.debug("Registered RequestLoggerMiddleware for chat");
        }
        if (retryBoundaryMiddleware != null) {
            manager.use(retryBoundaryMiddleware);
            log.debug("Registered RetryBoundaryMiddleware");
        }
        if (retryMiddleware != null) {
            manager.use(retryMiddleware);
            log.debug("Registered RetryMiddleware");
        }
        if (loggingMiddleware != null) {
            manager.use(loggingMiddleware);
            log.debug("Registered UnifiedLoggingMiddleware for chat");
        }

        return manager;
    }

    /**
     * 配置 StreamMiddlewareManager
     */
    @Bean
    @ConditionalOnMissingBean
    public StreamMiddlewareManager streamMiddlewareManager(
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            UnifiedLoggingMiddleware loggingMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RetryMiddleware<ChatMessage> retryMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RetryBoundaryMiddleware retryBoundaryMiddleware,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            RequestLoggerMiddleware requestLoggerMiddleware) {
        log.debug("Initializing StreamMiddlewareManager");
        StreamMiddlewareManager manager = new StreamMiddlewareManager();

        if (requestLoggerMiddleware != null) {
            manager.use(requestLoggerMiddleware);
            log.debug("Registered RequestLoggerMiddleware for stream");
        }

        if (retryBoundaryMiddleware != null) {
            manager.use(retryBoundaryMiddleware);
            log.debug("Registered RetryBoundaryMiddleware for stream");
        }
        if (retryMiddleware != null) {
            manager.use(retryMiddleware);
            log.debug("Registered RetryMiddleware for stream");
        }
        if (loggingMiddleware != null) {
            manager.use(loggingMiddleware);
            log.debug("Registered UnifiedLoggingMiddleware for stream");
        }

        return manager;
    }

    /**
     * 配置 LightAIClient
     * 用户的主要入口
     */
    @Bean
    @ConditionalOnMissingBean
    public LightAIClient lightAIClient(ProviderRegistry providerRegistry,
                                      AIEngineRegistry aiEngineRegistry,
                                      MiddlewareManager<ChatMessage> middlewareManager,
                                      StreamMiddlewareManager streamMiddlewareManager) {
        log.debug("Initializing LightAIClient");
        return new LightAIClient(providerRegistry, aiEngineRegistry, middlewareManager, streamMiddlewareManager);
    }
}
