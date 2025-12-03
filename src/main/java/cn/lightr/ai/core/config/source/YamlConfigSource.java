package cn.lightr.ai.core.config.source;

import cn.lightr.ai.autoconfigure.LightAiProperties;
import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * YAML配置源实现
 * 从application.yml中的lightr.ai.providers读取Provider配置
 * 直接使用 ProviderConfig，与 JSON 配置保持一致
 *
 * @author Lightr
 */
@Slf4j
public class YamlConfigSource implements ProviderConfigSource {

    private final LightAiProperties properties;

    public YamlConfigSource(LightAiProperties properties) {
        this.properties = properties;
        log.debug("YAMLConfigurationSourceInitialization");
    }

    @Override
    public List<ProviderConfig> loadConfigs() {
        try {
            Map<String, ProviderConfig> providers = properties.getProviders();

            if (providers == null || providers.isEmpty()) {
                log.debug("NoProviderFoundForYAMLConfiguration");
                return Collections.emptyList();
            }

            List<ProviderConfig> configs = new ArrayList<>();

            // 直接使用 ProviderConfig，只需设置 id 和 name（如果未设置）
            for (Map.Entry<String, ProviderConfig> entry : providers.entrySet()) {
                String providerId = entry.getKey();
                ProviderConfig config = entry.getValue();

                // 设置 id（如果未设置）
                if (config.getId() == null || config.getId().isEmpty()) {
                    config.setId(providerId);
                }

                // 设置 name（如果未设置，使用 id）
                if (config.getName() == null || config.getName().isEmpty()) {
                    config.setName(providerId);
                }

                configs.add(config);
                log.debug("LoadProviderConfigurationFromYAML: id={}, type={}", providerId, config.getType());
            }

            log.debug("SuccessfullyLoadedFromYAML {} ProviderConfiguration", configs.size());
            return configs;

        } catch (Exception e) {
            log.error("FailedToLoadYAMLConfiguration", e);
            return Collections.emptyList();
        }
    }

    @Override
    public String getSourceName() {
        return "yaml-config";
    }

    @Override
    public int getPriority() {
        // 优先级高于JSON (50 < 100)
        return 50;
    }
}
