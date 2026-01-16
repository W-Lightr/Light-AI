package cn.lightr.ai.core.provider;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.config.source.ProviderConfigSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 动态Provider管理器
 * 负责Provider的初始化和动态刷新
 *
 * @author Lightr
 */
@Slf4j
public class DynamicProviderManager implements ApplicationRunner {

    private final List<ProviderConfigSource> configSources;
    private final ProviderFactory providerFactory;
    private final ProviderRegistry providerRegistry;

    public DynamicProviderManager(
            List<ProviderConfigSource> configSources,
            ProviderFactory providerFactory,
            ProviderRegistry providerRegistry) {
        this.configSources = configSources;
        this.providerFactory = providerFactory;
        this.providerRegistry = providerRegistry;

        // 按优先级排序配置源
        this.configSources.sort(Comparator.comparingInt(ProviderConfigSource::getPriority));
    }

    @Override
    public void run(ApplicationArguments args) {
        loadAndInitialize();
        log.debug("ProvidersInitializationComplete，Total {} ", providerRegistry.count());
    }

    /**
     * 手动刷新所有Providers
     * 从配置源重新加载配置并更新引擎
     *
     * 使用示例:
     * <pre>
     * @Autowired
     * private DynamicProviderManager manager;
     *
     * // 刷新配置
     * manager.refresh();
     * </pre>
     */
    public synchronized void refresh() {
        try {
            // 记录旧配置
            Map<String, ProviderConfig> oldConfigs = providerRegistry.getAll().stream()
                .collect(Collectors.toMap(ProviderConfig::getId, c -> c));

            // 加载新配置
            Map<String, ProviderConfig> newConfigs = loadConfigs();

            // 对比并更新
            updateProviders(oldConfigs, newConfigs);

            log.debug("ProvidersRefreshComplete，CurrentTotal {} ", providerRegistry.count());
        } catch (Exception e) {
            log.error("FailedToRefreshProviders", e);
            throw new RuntimeException("Failed to refresh providers", e);
        }
    }

    /**
     * 刷新单个Provider
     *
     * @param providerId Provider ID
     */
    public void refreshProvider(String providerId) {
        log.debug("RefreshProvider: {}", providerId);

        try {
            // 从配置源查找配置
            ProviderConfig config = findConfig(providerId);
            if (config == null) {
                log.warn("ProviderConfigurationNotFound: {}", providerId);
                providerFactory.removeProvider(providerId);
                return;
            }

            // 重新加载
            providerFactory.reloadProvider(config);
            log.info("ProviderRefreshSucceeded: {}", providerId);
        } catch (Exception e) {
            log.error("FailedToRefreshProvider: {}", providerId, e);
            throw new RuntimeException("Failed to refresh provider: " + providerId, e);
        }
    }

    /**
     * 初始化加载
     */
    private void loadAndInitialize() {
        Map<String, ProviderConfig> configs = loadConfigs();

        for (ProviderConfig config : configs.values()) {
            try {
                providerFactory.initializeProvider(config);
            } catch (Exception e) {
                log.error("InitializationProviderFailed: {}", config.getId(), e);
            }
        }
    }

    /**
     * 从所有配置源加载配置
     */
    private Map<String, ProviderConfig> loadConfigs() {
        Map<String, ProviderConfig> allConfigs = new LinkedHashMap<>();

        for (ProviderConfigSource source : configSources) {
            try {
                List<ProviderConfig> configs = source.loadConfigs();
                log.debug("From {} Loaded {} Configuration", source.getSourceName(), configs.size());

                // 后加载的配置会覆盖先加载的（按优先级）
                for (ProviderConfig config : configs) {
                    if (config.getEnabled()){
                        allConfigs.put(config.getId(), config);
                    }
                }
            } catch (Exception e) {
                log.debug("FailedToLoadFromConfigurationSource: {}", source.getSourceName(), e);
            }
        }

        return allConfigs;
    }

    /**
     * 查找指定ID的配置
     */
    private ProviderConfig findConfig(String providerId) {
        for (ProviderConfigSource source : configSources) {
            try {
                List<ProviderConfig> configs = source.loadConfigs();
                Optional<ProviderConfig> found = configs.stream()
                    .filter(c -> providerId.equals(c.getId()))
                    .findFirst();
                if (found.isPresent()) {
                    return found.get();
                }
            } catch (Exception e) {
                log.error("Failed to find configuration from configuration source: {}", source.getSourceName(), e);
            }
        }
        return null;
    }

    /**
     * 更新Providers
     * 对比新旧配置，增量更新
     */
    private void updateProviders(
            Map<String, ProviderConfig> oldConfigs,
            Map<String, ProviderConfig> newConfigs) {

        // 1. 处理删除的Provider
        for (String oldId : oldConfigs.keySet()) {
            if (!newConfigs.containsKey(oldId)) {
                log.debug("移除Provider: {}", oldId);
                providerFactory.removeProvider(oldId);
            }
        }

        // 2. 处理新增和修改的Provider
        for (Map.Entry<String, ProviderConfig> entry : newConfigs.entrySet()) {
            String id = entry.getKey();
            ProviderConfig newConfig = entry.getValue();
            ProviderConfig oldConfig = oldConfigs.get(id);

            if (oldConfig == null) {
                // 新增
                log.debug("新增Provider: {}", id);
                providerFactory.initializeProvider(newConfig);
            } else if (!configEquals(oldConfig, newConfig)) {
                // 修改
                log.debug("更新Provider: {}", id);
                providerFactory.reloadProvider(newConfig);
            } else {
                // 未变化，跳过
                log.debug("Provider未变化，跳过: {}", id);
            }
        }
    }

    /**
     * 比较两个配置是否相同
     */
    private boolean configEquals(ProviderConfig c1, ProviderConfig c2) {
        return Objects.equals(c1.getType(), c2.getType())
            && Objects.equals(c1.getModel(), c2.getModel())
            && Objects.equals(c1.getBaseUrl(), c2.getBaseUrl())
            && Objects.equals(c1.getApiKey(), c2.getApiKey())
            && Objects.equals(c1.getEnabled(), c2.getEnabled())
            && Objects.equals(c1.getExtraBody().isEmpty(), c2.getExtraBody().isEmpty())
            && Objects.equals(c1.getExtraArg().isEmpty(), c2.getExtraArg().isEmpty());
    }

    /**
     * 获取所有配置源
     */
    public List<String> getConfigSourceNames() {
        return configSources.stream()
            .map(ProviderConfigSource::getSourceName)
            .collect(Collectors.toList());
    }
}
