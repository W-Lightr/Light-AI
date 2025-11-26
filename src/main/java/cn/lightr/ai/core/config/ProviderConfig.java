package cn.lightr.ai.core.config;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.aop.framework.ProxyConfig;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Lightr
 * Provider 配置类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProviderConfig {

    /**
     * Provider 的唯一标识符
     */
    @JsonProperty("id")
    private String id;

    /**
     * Provider 类型 (openai, anthropic, gemini 等)
     */
    @JsonProperty("type")
    private String type;

    /**
     * Provider 显示名称
     */
    @JsonProperty("name")
    private String name;

    /**
     * API 基础 URL
     */
    @JsonProperty("baseUrl")
    private String baseUrl;

    /**
     * 自定义后缀路径
     */
    @JsonProperty("completionsPath")
    private String completionsPath;
    /**
     * API Key
     */
    @JsonProperty("apiKey")
    private String apiKey;

    /**
     * 默认模型
     */
    @JsonProperty("model")
    private String model;

    /**
     * 是否启用
     */
    @JsonProperty("enabled")
    @Builder.Default
    private Boolean enabled = true;

    /**
     * Provider 别名列表
     */
    @JsonProperty("aliases")
    private java.util.List<String> aliases;

    /**
     * 自定义头部
     */
    @JsonProperty("headers")
    private MultiValueMap<String, String> headers;

    /**
     * 额外配置参数 如temperature, max_tokens, top_p, presence_penalty, frequency_penalty, logit_bias
     */
    @JsonProperty("extraArg")
    private Map<String, Object> extraArg;

    /**
     * 模型额外配置参数
     */
    @JsonProperty("extraBody")
    private Map<String, Object> extraBody;

    /**
     * 超时时间(毫秒)
     */
    @JsonProperty("timeout")
    @Builder.Default
    private Integer timeout = 60000;

    /**
     * 最大重试次数
     */
    @JsonProperty("maxRetries")
    @Builder.Default
    private Integer maxRetries = 3;

    /**
     * 是否支持流式响应
     */
    @JsonProperty("stream")
    @Builder.Default
    private Boolean stream = true;

    /**
     * 是否支持函数调用
     */
    @JsonProperty("functions")
    @Builder.Default
    private Boolean functions = true;

    /**
     * 是否支持视觉(图片输入)
     */
    @JsonProperty("vision")
    @Builder.Default
    private Boolean vision = false;

    /**
     * 代理配置
     */
    @JsonProperty("proxy")
    private ProxyConfig proxy;

    /**
     * 速率限制配置
     */
    @JsonProperty("rateLimit")
    private RateLimitConfig rateLimit;

    /**
     * 引擎类型
     */
    @JsonProperty("engineType")
    private String engineType;
    /**
     * 获取或初始化 headers
     */
    public MultiValueMap<String, String> getHeaders() {
        if (headers == null) {
            headers = new LinkedMultiValueMap<>();
        }
        return headers;
    }

    /**
     * 获取或初始化 extraArg
     */
    public Map<String, Object> getExtraArg() {
        if (extraArg == null) {
            extraArg = new HashMap<>();
        }
        return extraArg;
    }
    /**
     * 获取或初始化 extraBody
     */
    public Map<String, Object> getExtraBody() {
        if (extraBody == null) {
            extraBody = new HashMap<>();
        }
        return extraBody;
    }

    /**
     * 添加自定义头部
     */
    public void addHeader(String key, String value) {
        getHeaders().put(key, Collections.singletonList(value));
    }

    /**
     * 添加额外参数
     */
    public void addExtraBody(String key, Object value) {
        getExtraBody().put(key, value);
    }
    public void addExtraArg(String key, Object value) {
        getExtraArg().put(key, value);
    }

    /**
     * 验证配置是否有效
     */
    public boolean isValid() {
        return id != null && !id.isEmpty()
                && type != null && !type.isEmpty()
                && baseUrl != null && !baseUrl.isEmpty()
                && apiKey != null && !apiKey.isEmpty();
    }
}
