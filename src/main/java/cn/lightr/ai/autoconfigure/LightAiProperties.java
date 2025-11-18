package cn.lightr.ai.autoconfigure;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Light AI Starter 配置属性
 *
 * @author Lightr
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai")
public class LightAiProperties {

    /**
     * 是否启用Light AI
     */
    private boolean enabled = true;

    /**
     * 配置相关属性
     */
    private Config config = new Config();

    /**
     * 配置类
     */
    @Data
    public static class Config {

        /**
         * 配置源类型
         * 支持: json, database, nacos
         */
        private String source = "json";

        /**
         * JSON配置文件路径
         * 支持: classpath:, file:
         */
        private String file = "classpath:ai-providers.json";

        /**
         * 是否在启动时自动初始化Provider
         */
        private boolean autoInit = true;
    }
}
