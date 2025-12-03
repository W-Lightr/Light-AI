package cn.lightr.ai.core.config.source;

import cn.lightr.ai.core.config.ProviderConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * JSON文件配置源（默认实现）
 * 从JSON文件加载Provider配置
 *
 * @author Lightr
 */
@Slf4j
public class JsonConfigSource implements ProviderConfigSource {

    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;
    private final String configPath;

    public JsonConfigSource(ObjectMapper objectMapper, ResourceLoader resourceLoader, String configPath) {
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
        this.configPath = configPath;

        log.debug("JSONConfigurationSourceInitialization，Profile: {}", configPath);
    }

    @Override
    public List<ProviderConfig> loadConfigs() {
        try {
            Resource resource = resourceLoader.getResource(configPath);

            if (!resource.exists()) {
                log.warn("ConfigurationFileDoesNotExist: {}", configPath);
                return Collections.emptyList();
            }

            ProvidersConfig config = objectMapper.readValue(
                resource.getInputStream(),
                ProvidersConfig.class
            );

            List<ProviderConfig> providers = config.getProviders();

            // 验证并过滤无效配置
            List<ProviderConfig> validProviders = new ArrayList<>();
            for (ProviderConfig provider : providers) {
                if (!provider.isValid()) {
                    log.warn("ProviderConfigurationInvalid: id={}, 必填参数缺失（id, type, baseUrl, apiKey）",
                            provider.getId());
                    continue; // 跳过无效配置
                }
                validProviders.add(provider);
            }

            log.debug("SuccessfullyLoadedFromJSON {} ProviderConfiguration", validProviders.size());

            return validProviders;
        } catch (Exception e) {
            log.error("FailedToLoadJSONConfiguration: {}", configPath, e);
            return Collections.emptyList();
        }
    }

    @Override
    public String getSourceName() {
        return "json-file";
    }

    @Override
    public int getPriority() {
        return 100; // 默认优先级
    }

    /**
     * JSON配置文件格式
     */
    @Data
    private static class ProvidersConfig {
        private List<ProviderConfig> providers;
    }
}
