package cn.lightr.ai.core.provider;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.AIEngineFactory;
import cn.lightr.ai.core.engine.AIEngineRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * Provider 工厂
 * 负责初始化Provider配置，创建并注册AIEngine
 *
 * @author Lightr
 */
@Slf4j
public class ProviderFactory {

    private final AIEngineFactory engineFactory;
    private final AIEngineRegistry engineRegistry;
    private final ProviderRegistry providerRegistry;

    public ProviderFactory(
            AIEngineFactory engineFactory,
            AIEngineRegistry engineRegistry,
            ProviderRegistry providerRegistry) {
        this.engineFactory = engineFactory;
        this.engineRegistry = engineRegistry;
        this.providerRegistry = providerRegistry;
    }

    /**
     * 初始化Provider
     * 根据配置创建AIEngine并注册
     *
     * @param config Provider配置
     */
    public void initializeProvider(ProviderConfig config) {
        try {
            log.debug("InitializationProvider: id={}, type={}, model={}",
                config.getId(), config.getType(), config.getModel());

            // 1. 创建AI引擎
            AIEngine engine = engineFactory.createEngine(config);

            // 2. 初始化引擎
            engine.initialize();

            // 3. 注册引擎到AIEngineRegistry
            engineRegistry.register(config.getId(), engine);

            // 4. 注册配置到ProviderRegistry
            providerRegistry.register(config.getId(), config);

            log.debug("ProviderInitializationSuccessful: id={}, engineType={}",
                config.getId(), engine.getType());

        } catch (Exception e) {
            log.error("InitializationProviderFailed: id={}, error={}",
                config.getId(), e.getMessage(), e);
            throw new RuntimeException("Failed to initialize provider: " + config.getId(), e);
        }
    }

    /**
     * 批量初始化Providers
     *
     * @param configs Provider配置列表
     */
    public void initializeProviders(Iterable<ProviderConfig> configs) {
        int successCount = 0;
        int failCount = 0;

        for (ProviderConfig config : configs) {
            try {
                initializeProvider(config);
                successCount++;
            } catch (Exception e) {
                failCount++;
                log.error("SkipFailedProvider: {}", config.getId());
            }
        }

        log.debug("ProvidersInitializationComplete: Success={}, Failed={}", successCount, failCount);
    }

    /**
     * 移除Provider
     *
     * @param providerId Provider ID
     */
    public void removeProvider(String providerId) {
        try {
            // 1. 从引擎注册表获取并关闭引擎
            engineRegistry.get(providerId).ifPresent(engine -> {
                try {
                    engine.shutdown();
                    log.debug("引擎已关闭: {}", providerId);
                } catch (Exception e) {
                    log.error("关闭引擎失败: {}", providerId, e);
                }
            });

            // 2. 从注册表移除
            engineRegistry.unregister(providerId);
            providerRegistry.remove(providerId);

            log.debug("Provider已移除: {}", providerId);

        } catch (Exception e) {
            log.error("移除Provider失败: {}", providerId, e);
            throw new RuntimeException("Failed to remove provider: " + providerId, e);
        }
    }

    /**
     * 重新加载Provider
     * 先移除再初始化
     *
     * @param config 新的配置
     */
    public void reloadProvider(ProviderConfig config) {
        log.debug("重新加载Provider: {}", config.getId());

        // 先移除旧的
        if (providerRegistry.get(config.getId()).isPresent()) {
            removeProvider(config.getId());
        }

        // 再初始化新的
        initializeProvider(config);
    }

    /**
     * 检查Provider是否已初始化
     *
     * @param providerId Provider ID
     * @return 是否已初始化
     */
    public boolean isProviderInitialized(String providerId) {
        return engineRegistry.get(providerId)
            .map(AIEngine::isAvailable)
            .orElse(false);
    }
}
