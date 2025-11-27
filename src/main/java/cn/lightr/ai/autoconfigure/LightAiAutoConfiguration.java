package cn.lightr.ai.autoconfigure;

import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.config.source.JsonConfigSource;
import cn.lightr.ai.core.config.source.ProviderConfigSource;
import cn.lightr.ai.core.config.source.YamlConfigSource;
import cn.lightr.ai.core.engine.AIEngineFactory;
import cn.lightr.ai.core.engine.AIEngineRegistry;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.MiddlewareManager;
import cn.lightr.ai.core.middleware.StreamMiddlewareManager;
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
@EnableConfigurationProperties(LightAiProperties.class)
public class LightAiAutoConfiguration {

    /**
     * 配置 ProviderRegistry
     */
    @Bean
    @ConditionalOnMissingBean
    public ProviderRegistry providerRegistry() {
        log.info("Initializing ProviderRegistry");
        return new ProviderRegistry();
    }

    /**
     * 配置 AIEngineRegistry
     */
    @Bean
    @ConditionalOnMissingBean
    public AIEngineRegistry aiEngineRegistry() {
        log.info("Initializing AIEngineRegistry");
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
        log.info("Initializing ProviderFactory");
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
        log.info("Initializing YamlConfigSource");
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
        log.info("Initializing JsonConfigSource with file: {}", properties.getConfig().getFile());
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
        log.info("Initializing DynamicProviderManager with {} config sources", configSources.size());
        DynamicProviderManager manager = new DynamicProviderManager(configSources, providerFactory, providerRegistry);

        // 自动初始化所有Provider
        try {
            manager.refresh();
            log.info("Successfully initialized all providers");
        } catch (Exception e) {
            log.error("Failed to initialize providers", e);
        }

        return manager;
    }

    /**
     * 配置统一日志中间件
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "lightr.ai.logging.enabled", havingValue = "true", matchIfMissing = true)
    public UnifiedLoggingMiddleware unifiedLoggingMiddleware(LightAiProperties properties) {
        log.info("Initializing UnifiedLoggingMiddleware");
        LightAiProperties.Logging loggingConfig = properties.getLogging();
        return new UnifiedLoggingMiddleware(
                loggingConfig.isLogRequestDetails(),
                loggingConfig.isLogResponseDetails(),
                loggingConfig.getMaxContentLength()
        );
    }

    /**
     * 配置 RetryMiddleware
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "lightr.ai.retry.enabled", havingValue = "true", matchIfMissing = true)
    public RetryMiddleware<ChatMessage> retryMiddleware(LightAiProperties properties) {
        log.info("Initializing RetryMiddleware");
        LightAiProperties.Retry retryConfig = properties.getRetry();

        RetryMiddleware<ChatMessage> middleware = new RetryMiddleware<>(
                retryConfig.getMaxAttempts(),
                Duration.ofSeconds(retryConfig.getInitialBackoffSeconds()),
                Duration.ofSeconds(retryConfig.getMaxBackoffSeconds())
        );

        if (retryConfig.isDisableSpringAiRetry()) {
            log.debug("Spring AI默认重试机制已禁用，使用Light AI的RetryMiddleware");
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
            RetryMiddleware<ChatMessage> retryMiddleware) {
        log.info("Initializing MiddlewareManager");
        MiddlewareManager<ChatMessage> manager = new MiddlewareManager<>();

        // 1. 先注册 RetryMiddleware（如果存在）
        // 重试中间件应该在最外层，这样才能对整个调用链进行重试
        if (retryMiddleware != null) {
            manager.use(retryMiddleware);
            log.info("Registered RetryMiddleware");
        }

        // 2. 再注册 UnifiedLoggingMiddleware（如果存在）
        // 日志中间件在重试内部，可以记录每次重试的详细信息
        if (loggingMiddleware != null) {
            manager.use(loggingMiddleware);
            log.info("Registered UnifiedLoggingMiddleware for chat");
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
            UnifiedLoggingMiddleware loggingMiddleware) {
        log.info("Initializing StreamMiddlewareManager");
        StreamMiddlewareManager manager = new StreamMiddlewareManager();

        // 注册统一日志中间件（如果存在）
        if (loggingMiddleware != null) {
            manager.use(loggingMiddleware);
            log.info("Registered UnifiedLoggingMiddleware for stream");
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
