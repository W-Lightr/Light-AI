package cn.lightr.ai.core.config.source;

import cn.lightr.ai.autoconfigure.LightAiProperties;
import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * YAML配置源实现
 * 从application.yml中的lightr.ai.providers读取Provider配置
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
            Map<String, LightAiProperties.ProviderProperties> providers = properties.getProviders();

            if (providers == null || providers.isEmpty()) {
                log.debug("NoProviderFoundForYAMLConfiguration");
                return Collections.emptyList();
            }

            List<ProviderConfig> configs = new ArrayList<>();

            for (Map.Entry<String, LightAiProperties.ProviderProperties> entry : providers.entrySet()) {
                String providerId = entry.getKey();
                LightAiProperties.ProviderProperties props = entry.getValue();

                // 转换为ProviderConfig
                ProviderConfig config = convertToProviderConfig(providerId, props);
                configs.add(config);

                log.debug("LoadProviderConfigurationFromYAML: id={}, type={}", providerId, props.getType());
            }

            log.debug("SuccessfullyLoadedFromYAML {} ProviderConfiguration", configs.size());
            return configs;

        } catch (Exception e) {
            log.error("FailedToLoadYAMLConfiguration", e);
            return Collections.emptyList();
        }
    }

    /**
     * 将ProviderProperties转换为ProviderConfig
     */
    private ProviderConfig convertToProviderConfig(String providerId, LightAiProperties.ProviderProperties props) {
        ProviderConfig.ProviderConfigBuilder builder = ProviderConfig.builder()
                .id(providerId)
                .type(props.getType())
                .name(props.getName() != null ? props.getName() : providerId)
                .baseUrl(props.getBaseUrl())
                .completionsPath(props.getCompletionsPath())
                .apiKey(props.getApiKey())
                .model(props.getModel())
                .enabled(props.getEnabled() != null ? props.getEnabled() : true)
                .timeout(props.getTimeout() != null ? props.getTimeout() : 60000)
                .maxRetries(props.getMaxRetries() != null ? props.getMaxRetries() : 3)
                .stream(props.getStream() != null ? props.getStream() : true)
                .engineType(props.getEngineType() != null ? props.getEngineType() : "spring-ai");

        // 转换headers
        if (props.getHeaders() != null && !props.getHeaders().isEmpty()) {
            MultiValueMap<String, String> headers = new LinkedMultiValueMap<>();
            props.getHeaders().forEach((key, value) ->
                headers.add(key, value)
            );
            builder.headers(headers);
        }

        // 设置extraArg和extraBody
        if (props.getExtraArg() != null && !props.getExtraArg().isEmpty()) {
            builder.extraArg(props.getExtraArg());
        }

        if (props.getExtraBody() != null && !props.getExtraBody().isEmpty()) {
            builder.extraBody(props.getExtraBody());
        }

        return builder.build();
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
