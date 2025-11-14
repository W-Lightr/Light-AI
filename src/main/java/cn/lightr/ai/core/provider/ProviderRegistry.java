package cn.lightr.ai.core.provider;

import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Provider 注册表
 * 管理所有 AI Provider 的注册、查询和别名解析
 */
@Slf4j
@Component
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
     * ChatClient 实例缓存 Map<providerId, ChatClient>
     */
    private final Map<String, ChatClient> chatClients = new ConcurrentHashMap<>();

    /**
     * Provider 工厂用于创建 ChatClient
     */
    private final ProviderFactory providerFactory;

    public ProviderRegistry(ProviderFactory providerFactory) {
        this.providerFactory = providerFactory;
    }

    /**
     * 注册 Provider
     */
    public void register(ProviderConfig config) {
        if (config == null || !config.isValid()) {
            log.warn("尝试注册无效的 Provider 配置: {}", config);
            return;
        }

        String id = config.getId();

        // 存储配置
        providers.put(id, config);

        // 注册别名
        if (config.getAliases() != null) {
            for (String alias : config.getAliases()) {
                aliases.put(alias, id);
                log.debug("注册别名: {} -> {}", alias, id);
            }
        }

        // 创建并缓存 ChatClient
        try {
            ChatClient client = providerFactory.createChatClient(config);
            chatClients.put(id, client);
            log.info("成功注册 Provider: {} (type: {})", id, config.getType());
        } catch (Exception e) {
            log.error("创建 ChatClient 失败: {}", id, e);
        }
    }

    /**
     * 批量注册 Providers
     */
    public void registerAll(List<ProviderConfig> configs) {
        if (configs == null) {
            return;
        }
        configs.forEach(this::register);
    }

    /**
     * 获取 Provider 配置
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
     * 获取 ChatClient
     */
    public Optional<ChatClient> getChatClient(String idOrAlias) {
        String resolvedId = resolve(idOrAlias);
        if (resolvedId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(chatClients.get(resolvedId));
    }

    /**
     * 解析别名到实际的 Provider ID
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
     * 注销 Provider
     */
    public void unregister(String id) {
        ProviderConfig config = providers.remove(id);
        if (config != null) {
            // 移除所有相关别名
            if (config.getAliases() != null) {
                config.getAliases().forEach(aliases::remove);
            }

            // 移除 ChatClient
            chatClients.remove(id);

            log.info("注销 Provider: {}", id);
        }
    }

    /**
     * 获取所有 Provider 配置
     */
    public List<ProviderConfig> getAll() {
        return new ArrayList<>(providers.values());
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
     */
    public List<ProviderConfig> getByType(String type) {
        return providers.values().stream()
                .filter(config -> type.equals(config.getType()))
                .collect(Collectors.toList());
    }

    /**
     * 检查 Provider 是否存在
     */
    public boolean has(String idOrAlias) {
        return resolve(idOrAlias) != null;
    }

    /**
     * 获取所有别名
     */
    public Map<String, String> getAllAliases() {
        return new HashMap<>(aliases);
    }

    /**
     * 清空所有注册的 Provider
     */
    public void clear() {
        providers.clear();
        aliases.clear();
        chatClients.clear();
        log.info("清空所有 Provider 注册");
    }

    /**
     * 获取注册的 Provider 数量
     */
    public int count() {
        return providers.size();
    }
}
