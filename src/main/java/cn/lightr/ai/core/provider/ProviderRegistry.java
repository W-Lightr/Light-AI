package cn.lightr.ai.core.provider;

import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Provider 注册表
 * 只管理Provider配置，不管理实例
 *
 * 新架构：
 * - 只存储ProviderConfig配置
 * - 不再存储ChatClient实例（移到AIEngineRegistry）
 * - 提供配置查询和别名解析
 * - 职责单一，专注于配置管理
 *
 * @author Lightr
 */
@Slf4j
public class ProviderRegistry {

    /**
     * Provider 配置存储 Map<providerId, ProviderConfig>
     */
    private final Map<String, ProviderConfig> providers = new ConcurrentHashMap<>();

    /**
     * 别名映射 Map<alias, providerId>
     */
    private final Map<String, String> aliases = new ConcurrentHashMap<>();

    /**
     * 注册 Provider 配置
     *
     * @param providerId Provider ID
     * @param config Provider配置
     */
    public void register(String providerId, ProviderConfig config) {
        if (config == null || !config.isValid()) {
            log.warn("AttemptToRegisterInvalidProviderConfiguration: {}", config);
            return;
        }

        // 存储配置
        providers.put(providerId, config);

        // 注册别名
        if (config.getAliases() != null) {
            for (String alias : config.getAliases()) {
                aliases.put(alias, providerId);
                log.debug("RegisterAlias: {} -> {}", alias, providerId);
            }
        }

        log.debug("RegisterProviderConfiguration: {} (type: {})", providerId, config.getType());
    }

    /**
     * 批量注册 Providers
     */
    public void registerAll(Map<String, ProviderConfig> configs) {
        if (configs == null) {
            return;
        }
        configs.forEach(this::register);
    }

    /**
     * 获取 Provider 配置
     * 支持通过ID或别名查询
     *
     * @param idOrAlias Provider ID 或别名
     * @return Provider配置
     */
    public Optional<ProviderConfig> get(String idOrAlias) {
        if (idOrAlias == null) {
            return Optional.empty();
        }

        // 直接查找
        ProviderConfig config = providers.get(idOrAlias);
        if (config != null) {
            return Optional.of(config);
        }

        // 通过别名查找
        String resolvedId = aliases.get(idOrAlias);
        if (resolvedId != null) {
            return Optional.ofNullable(providers.get(resolvedId));
        }

        return Optional.empty();
    }

    /**
     * 解析别名到实际的 Provider ID
     *
     * @param aliasOrId Provider ID 或别名
     * @return 实际的Provider ID
     */
    public String resolve(String aliasOrId) {
        if (aliasOrId == null) {
            return null;
        }

        // 如果直接存在,返回
        if (providers.containsKey(aliasOrId)) {
            return aliasOrId;
        }

        // 查找别名
        return aliases.get(aliasOrId);
    }

    /**
     * 移除 Provider 配置
     *
     * @param providerId Provider ID
     */
    public void remove(String providerId) {
        ProviderConfig config = providers.remove(providerId);
        if (config != null) {
            // 移除所有相关别名
            if (config.getAliases() != null) {
                config.getAliases().forEach(aliases::remove);
            }

            log.debug("RemoveProviderConfiguration: {}", providerId);
        }
    }

    /**
     * 获取所有 Provider 配置
     */
    public List<ProviderConfig> getAll() {
        return new ArrayList<>(providers.values());
    }

    /**
     * 获取所有 Provider ID
     */
    public List<String> getAllIds() {
        return new ArrayList<>(providers.keySet());
    }

    /**
     * 获取所有已启用的 Provider
     */
    public List<ProviderConfig> getAllEnabled() {
        return providers.values().stream()
                .filter(config -> Boolean.TRUE.equals(config.getEnabled()))
                .collect(Collectors.toList());
    }

    /**
     * 获取指定类型的所有 Provider
     *
     * @param type Provider类型
     * @return 指定类型的Provider列表
     */
    public List<ProviderConfig> getByType(String type) {
        return providers.values().stream()
                .filter(config -> type.equals(config.getType()))
                .collect(Collectors.toList());
    }

    /**
     * 检查 Provider 是否存在
     *
     * @param idOrAlias Provider ID 或别名
     * @return 是否存在
     */
    public boolean has(String idOrAlias) {
        return resolve(idOrAlias) != null;
    }

    /**
     * 获取所有别名映射
     */
    public Map<String, String> getAllAliases() {
        return new HashMap<>(aliases);
    }

    /**
     * 清空所有注册的 Provider 配置
     */
    public void clear() {
        providers.clear();
        aliases.clear();
        log.debug("ClearAllProviderConfigurations");
    }

    /**
     * 获取注册的 Provider 数量
     */
    public int count() {
        return providers.size();
    }

    /**
     * 更新 Provider 配置
     *
     * @param providerId Provider ID
     * @param config 新的配置
     */
    public void update(String providerId, ProviderConfig config) {
        if (config == null || !config.isValid()) {
            log.warn("AttemptToUpdateToInvalidConfiguration: {}", providerId);
            return;
        }

        // 先移除旧的别名
        ProviderConfig oldConfig = providers.get(providerId);
        if (oldConfig != null && oldConfig.getAliases() != null) {
            oldConfig.getAliases().forEach(aliases::remove);
        }

        // 注册新配置
        register(providerId, config);

        log.debug("UpdateProviderConfiguration: {}", providerId);
    }
}
