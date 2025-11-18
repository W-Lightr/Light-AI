package cn.lightr.ai.autoconfigure;

import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.config.source.JsonConfigSource;
import cn.lightr.ai.core.config.source.ProviderConfigSource;
import cn.lightr.ai.core.engine.AIEngineFactory;
import cn.lightr.ai.core.engine.AIEngineRegistry;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.MiddlewareManager;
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
    public AIEngineFactory aiEngineFactory() {
        log.info("Initializing AIEngineFactory");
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
     * 配置 MiddlewareManager
     */
    @Bean
    @ConditionalOnMissingBean
    public MiddlewareManager<ChatMessage> middlewareManager() {
        log.info("Initializing MiddlewareManager");
        return new MiddlewareManager<>();
    }

    /**
     * 配置 LightAIClient
     * 用户的主要入口
     */
    @Bean
    @ConditionalOnMissingBean
    public LightAIClient lightAIClient(ProviderRegistry providerRegistry,
                                      AIEngineRegistry aiEngineRegistry,
                                      MiddlewareManager<ChatMessage> middlewareManager) {
        log.info("Initializing LightAIClient");
        return new LightAIClient(providerRegistry, aiEngineRegistry, middlewareManager);
    }
}
