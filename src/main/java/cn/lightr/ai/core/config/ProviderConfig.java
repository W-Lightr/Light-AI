package cn.lightr.ai.core.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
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
     * 最大重试次数
     */
    @JsonProperty("maxRetries")
    @Builder.Default
    private Integer maxRetries = 3;

    /**
     * HTTP 客户端配置（Reactor Netty）
     */
    @JsonProperty("httpClient")
    @Builder.Default
    private HttpClientConfig httpClient = new HttpClientConfig();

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
    private cn.lightr.ai.core.config.ProxyConfig proxy;

    /**
     * 速率限制配置
     */
    // @JsonProperty("rateLimit")
    // private RateLimitConfig rateLimit;

    /**
     * 引擎类型
     */
    @JsonProperty("engineType")
    @Builder.Default
    private String engineType = "spring-ai";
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
     * 获取或初始化 httpClient
     */
    public HttpClientConfig getHttpClient() {
        if (httpClient == null) {
            httpClient = new HttpClientConfig();
        }
        return httpClient;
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

    /**
     * HTTP 客户端配置（Reactor Netty 生产级配置）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HttpClientConfig {

        /**
         * 连接超时时间（毫秒）
         * 生产环境推荐: 5000-10000ms
         */
        @JsonProperty("connectTimeout")
        @Builder.Default
        private Integer connectTimeout = 10000;

        /**
         * 读超时时间（毫秒）
         * 生产环境推荐: 30000-180000（AI 请求可能较慢）
         */
        @JsonProperty("readTimeout")
        @Builder.Default
        private Integer readTimeout = 180000;

        /**
         * 写超时时间（毫秒）
         * 生产环境推荐: 30000-60000ms
         */
        @JsonProperty("writeTimeout")
        @Builder.Default
        private Integer writeTimeout = 30000;

        /**
         * 响应超时时间（毫秒）
         * 生产环境推荐: 60000-120000ms（流式响应可能需要更长时间）
         */
        @JsonProperty("responseTimeout")
        @Builder.Default
        private Integer responseTimeout = 300000;

        /**
         * 连接池最大连接数
         * 生产环境推荐: 100-500（根据实际 QPS 调整）
         */
        @JsonProperty("maxConnections")
        @Builder.Default
        private Integer maxConnections = 500;

        /**
         * 每个主机的最大连接数
         * 生产环境推荐: 50-100
         */
        @JsonProperty("maxConnectionsPerHost")
        @Builder.Default
        private Integer maxConnectionsPerHost = 50;

        /**
         * 连接池获取连接的最大等待时间（毫秒）
         * 生产环境推荐: 5000-10000ms
         */
        @JsonProperty("pendingAcquireTimeout")
        @Builder.Default
        private Integer pendingAcquireTimeout = 10000;

        /**
         * 连接池最大挂起请求数
         * 生产环境推荐: 1000-5000（根据实际 QPS 调整）
         */
        @JsonProperty("maxPendingAcquires")
        @Builder.Default
        private Integer maxPendingAcquires = 1000;

        /**
         * 空闲连接超时时间（毫秒）
         * 生产环境推荐: 60000-300000ms（1-5分钟）
         * null 表示使用默认值
         */
        @JsonProperty("maxIdleTime")
        @Builder.Default
        private Integer maxIdleTime = 300000;

        /**
         * 连接的最大生命周期时间（毫秒）
         * 生产环境推荐: 600000-1800000ms（10-30分钟）
         * null 表示不限制
         */
        @JsonProperty("maxLifeTime")
        @Builder.Default
        private Integer maxLifeTime = 1800000;

        /**
         * 连接池驱逐器运行间隔（毫秒）
         * 生产环境推荐: 30000-60000ms
         */
        @JsonProperty("evictionInterval")
        @Builder.Default
        private Integer evictionInterval = 60000;

        /**
         * 是否启用 TCP KeepAlive
         * 生产环境推荐: true
         */
        @JsonProperty("keepAlive")
        @Builder.Default
        private Boolean keepAlive = true;

        /**
         * 是否启用 TCP NoDelay（禁用 Nagle 算法）
         * 生产环境推荐: true（减少延迟）
         */
        @JsonProperty("tcpNoDelay")
        @Builder.Default
        private Boolean tcpNoDelay = true;

        /**
         * 是否启用连接池指标监控
         * 生产环境推荐: true
         */
        @JsonProperty("metricsEnabled")
        @Builder.Default
        private Boolean metricsEnabled = true;

        /**
         * 是否启用 HTTP/2
         * 生产环境推荐: false（大多数 AI API 使用 HTTP/1.1）
         */
        @JsonProperty("http2Enabled")
        @Builder.Default
        private Boolean http2Enabled = false;

        /**
         * 是否启用请求/响应日志
         * 生产环境推荐: false（性能考虑，使用专门的日志拦截器）
         */
        @JsonProperty("wiretap")
        @Builder.Default
        private Boolean wiretap = false;

        /**
         * 是否启用连接池（推荐启用以提高性能）
         * 生产环境推荐: true
         */
        @JsonProperty("poolEnabled")
        @Builder.Default
        private Boolean poolEnabled = true;

        /**
         * 是否跟随重定向
         * 生产环境推荐: true
         */
        @JsonProperty("followRedirect")
        @Builder.Default
        private Boolean followRedirect = true;

        /**
         * 是否压缩请求体
         * 生产环境推荐: true
         */
        @JsonProperty("compress")
        @Builder.Default
        private Boolean compress = true;
    }
}
