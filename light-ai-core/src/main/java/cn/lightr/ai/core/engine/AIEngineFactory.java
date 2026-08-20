package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.config.ProxyConfig;
import cn.lightr.ai.core.engine.custom.CustomAIEngine;
import cn.lightr.ai.core.engine.springai.SpringAIEngine;
import com.openai.client.OpenAIClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.http.okhttp.AnthropicHttpClientBuilderCustomizer;
import org.springframework.ai.anthropic.http.okhttp.SpringAiAnthropicHttpClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient;
import org.springframework.ai.openai.setup.OpenAiSetup;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * AI引擎工厂
 * 根据配置创建对应的AI引擎实例
 *
 * <p>Spring AI 2.0 起 OpenAI / Anthropic 均基于官方厂商 SDK 客户端构建。
 * HTTP 层定制（代理、超时、SSL、连接池）通过 {@link OpenAiHttpClientBuilderCustomizer}
 * / {@link AnthropicHttpClientBuilderCustomizer} 作用于 Spring AI 自带的
 * {@link SpringAiOpenAiHttpClient} / {@link SpringAiAnthropicHttpClient}（底层 okhttp）。
 *
 * @author Lightr
 */
@Slf4j
public class AIEngineFactory {

    /**
     * 创建AI引擎
     *
     * @param config Provider配置
     * @return AI引擎实例
     */
    public AIEngine createEngine(ProviderConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("ProviderConfig cannot be null");
        }
        log.debug("CreateAIEngine: type={}, provider={}", config.getEngineType(), config.getType());
        switch (config.getEngineType()) {
            case "spring-ai":
                return createSpringAIEngine(config);
            case "custom":
                return createCustomEngine(config);
            default:
                log.warn("UnknownEngineType: {}, UsingTheSpringAI", config.getEngineType());
                return createSpringAIEngine(config);
        }
    }


    /**
     * 创建Spring AI引擎
     */
    private AIEngine createSpringAIEngine(ProviderConfig config) {
        ChatModel chatModel = createSpringAIChatModel(config);
        return new SpringAIEngine(config.getId(), chatModel);
    }

    /**
     * 创建Spring AI ChatModel
     */
    private ChatModel createSpringAIChatModel(ProviderConfig config) {
        String providerType = config.getType().toLowerCase();

        switch (providerType) {
            case "openai":
            case "azure-openai":
            case "deepseek":
            case "moonshot":
                return createOpenAiCompatibleModel(config);
            case "anthropic":
            case "claude":
                return createAnthropicModel(config);

            // 可以添加其他Spring AI支持的模型

            default:
                log.warn("UnknownProviderType: {}, UsingOpenAICompatibilityMode", providerType);
                return createOpenAiCompatibleModel(config);
        }
    }

    /**
     * 创建OpenAI兼容的模型
     *
     * <p>Spring AI 2.0 使用官方 OpenAI Java SDK（{@link OpenAIClient}），
     * 通过 {@link OpenAiSetup#setupSyncClient} 构建客户端：baseUrl / apiKey / 自定义头 /
     * 代理 / 超时 / 最大重试均在此配置，HTTP 深度定制（SSL、连接池、调试日志）通过
     * {@link OpenAiHttpClientBuilderCustomizer} 注入。
     */
    private ChatModel createOpenAiCompatibleModel(ProviderConfig config) {
        ProviderConfig.HttpClientConfig httpConfig = config.getHttpClient();

        // 创建 OpenAIClient（官方 SDK），配置 API Key / Base URL / 自定义头 / 代理 / 超时
        OpenAIClient client = OpenAiSetup.setupSyncClient(
                resolveBaseUrl(config),          // baseUrl（折算 completionsPath）
                config.getApiKey(),              // apiKey
                null,                            // credential
                null,                            // microsoftDeploymentName
                null,                            // azureOpenAIServiceVersion
                null,                            // organizationId
                false,                           // microsoftFoundry
                false,                           // githubModels
                config.getModel(),               // model
                Duration.ofMillis(httpConfig.getResponseTimeout()), // 超时
                config.getMaxRetries() != null ? config.getMaxRetries() : 3, // 最大重试
                createJavaProxy(config.getProxy()), // 代理
                toSingleValueMap(config.getHeaders()), // 自定义请求头
                null,                            // observationRegistry
                null,                            // meterRegistry
                createOpenAiHttpClientBuilderCustomizers(config)); // HTTP 自定义器

        // 配置Chat Options
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
                .extraBody(config.getExtraBody())
                .model(config.getModel());

        // 应用通用参数配置
        applyCommonChatOptions(config, new ChatOptionsAdapter() {
            @Override
            public void setTemperature(Double value) {
                optionsBuilder.temperature(value);
            }

            @Override
            public void setMaxTokens(Integer value) {
                optionsBuilder.maxTokens(value);
            }

            @Override
            public void setTopP(Double value) {
                optionsBuilder.topP(value);
            }
        });

        // OpenAI特有参数
        if (config.getExtraArg() != null) {
            if (config.getExtraArg().containsKey("frequencyPenalty")) {
                Object penalty = config.getExtraArg().get("frequencyPenalty");
                optionsBuilder.frequencyPenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
            }

            if (config.getExtraArg().containsKey("presencePenalty")) {
                Object penalty = config.getExtraArg().get("presencePenalty");
                optionsBuilder.presencePenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
            }
        }

        OpenAiChatOptions options = optionsBuilder.build();

        // 使用Builder模式创建OpenAiChatModel（SDK 2.0：openAiClient + options）
        return OpenAiChatModel.builder()
            .openAiClient(client)
            .options(options)
            .build();
    }

    /**
     * 创建Anthropic兼容的模型
     * 支持Claude系列模型
     *
     * <p>Spring AI 2.0 中 Anthropic 客户端由模型从 {@link AnthropicChatOptions} 的
     * apiKey / baseUrl / timeout / maxRetries 自动构建，HTTP 深度定制通过
     * {@link AnthropicHttpClientBuilderCustomizer} 注入。
     */
    private ChatModel createAnthropicModel(ProviderConfig config) {
        ProviderConfig.HttpClientConfig httpConfig = config.getHttpClient();

        // 配置Chat Options（连接信息在 2.0 中经 options 传递）
        AnthropicChatOptions.Builder optionsBuilder = AnthropicChatOptions.builder()
                .model(config.getModel())
                .apiKey(config.getApiKey())
                .baseUrl(resolveBaseUrl(config))
                .timeout(Duration.ofMillis(httpConfig.getResponseTimeout()))
                .maxRetries(config.getMaxRetries() != null ? config.getMaxRetries() : 3);

        // 自定义请求头
        Map<String, String> headers = toSingleValueMap(config.getHeaders());
        if (!headers.isEmpty()) {
            optionsBuilder.httpHeaders(headers);
        }

        // 应用通用参数配置
        applyCommonChatOptions(config, new ChatOptionsAdapter() {
            @Override
            public void setTemperature(Double value) {
                optionsBuilder.temperature(value);
            }

            @Override
            public void setMaxTokens(Integer value) {
                optionsBuilder.maxTokens(value);
            }

            @Override
            public void setTopP(Double value) {
                optionsBuilder.topP(value);
            }
        });

        // Anthropic特有参数
        if (config.getExtraArg() != null) {
            // topK参数
            if (config.getExtraArg().containsKey("topK")) {
                Object topK = config.getExtraArg().get("topK");
                optionsBuilder.topK(topK instanceof Number ? ((Number) topK).intValue() : null);
            }

            // stopSequences参数
            if (config.getExtraArg().containsKey("stopSequences")) {
                Object stopSequences = config.getExtraArg().get("stopSequences");
                if (stopSequences instanceof java.util.List) {
                    optionsBuilder.stopSequences((java.util.List<String>) stopSequences);
                }
            }
        }

        AnthropicChatOptions options = optionsBuilder.build();

        // 使用Builder模式创建AnthropicChatModel（2.0：options 携带连接信息 + HTTP 自定义器）
        return AnthropicChatModel.builder()
            .options(options)
            .httpClientBuilderCustomizers(createAnthropicHttpClientBuilderCustomizers(config))
            .build();
    }

    /**
     * 创建 OpenAI HTTP 客户端自定义器（okhttp）
     * 覆盖：超时、连接池、代理认证、insecure SSL、调试日志
     *
     * <p>注意：代理地址本身已通过 {@link OpenAiSetup#setupSyncClient} 传入；
     * okhttp 的连接池模型与 Reactor Netty 不同（空闲连接数 + keep-alive 时长），
     * maxConnections / maxLifeTime / evictionInterval / metricsEnabled 无直接对应项，
     * 连接超时使用 okhttp 默认 10s（与默认配置一致）。
     */
    private List<OpenAiHttpClientBuilderCustomizer> createOpenAiHttpClientBuilderCustomizers(ProviderConfig config) {
        List<OpenAiHttpClientBuilderCustomizer> customizers = new ArrayList<>();
        ProviderConfig.HttpClientConfig http = config.getHttpClient();
        ProxyConfig proxy = config.getProxy();

        // 请求/响应超时
        customizers.add(builder -> builder.timeout(Duration.ofMillis(http.getResponseTimeout())));

        // 连接池：空闲连接数 + keep-alive 时长
        customizers.add(builder -> {
            Integer maxIdle = Boolean.TRUE.equals(http.getPoolEnabled()) ? http.getMaxConnectionsPerHost() : 0;
            builder.maxIdleConnections(maxIdle);
            builder.keepAliveDuration(Duration.ofMillis(http.getMaxIdleTime()));
        });

        // 代理认证（代理本身经 setupSyncClient 配置）
        if (hasProxyAuth(proxy)) {
            customizers.add(builder -> builder.proxyAuthenticator(
                    com.openai.core.http.ProxyAuthenticator.basic(proxy.getUsername(), proxy.getPassword())));
        }

        // insecure SSL（信任所有证书，仅开发环境）
        if (proxy != null && Boolean.TRUE.equals(proxy.getInsecure())) {
            customizers.add(builder -> applyInsecureSsl(builder));
        }

        // 调试日志（对应原 wiretap）
        if (Boolean.TRUE.equals(http.getWiretap())) {
            customizers.add(builder -> builder.interceptor(new LoggingInterceptor()));
            log.warn("Wiretap (debug logging) is ENABLED for provider {}. " +
                    "This may impact performance in production!", config.getId());
        }

        log.debug("OpenAI okhttp configured for provider {}: timeout={}ms, poolEnabled={}, maxConnectionsPerHost={}",
                config.getId(), http.getResponseTimeout(), http.getPoolEnabled(), http.getMaxConnectionsPerHost());
        return customizers;
    }

    /**
     * 创建 Anthropic HTTP 客户端自定义器（okhttp）
     * 覆盖：代理、代理认证、超时、连接池、insecure SSL、调试日志
     */
    private List<AnthropicHttpClientBuilderCustomizer> createAnthropicHttpClientBuilderCustomizers(ProviderConfig config) {
        List<AnthropicHttpClientBuilderCustomizer> customizers = new ArrayList<>();
        ProviderConfig.HttpClientConfig http = config.getHttpClient();
        ProxyConfig proxy = config.getProxy();

        // 请求/响应超时
        customizers.add(builder -> builder.timeout(Duration.ofMillis(http.getResponseTimeout())));

        // 连接池：空闲连接数 + keep-alive 时长
        customizers.add(builder -> {
            Integer maxIdle = Boolean.TRUE.equals(http.getPoolEnabled()) ? http.getMaxConnectionsPerHost() : 0;
            builder.maxIdleConnections(maxIdle);
            builder.keepAliveDuration(Duration.ofMillis(http.getMaxIdleTime()));
        });

        // 代理（Anthropic 无 setupSyncClient，代理经自定义器配置）
        java.net.Proxy javaProxy = createJavaProxy(proxy);
        if (javaProxy != null) {
            customizers.add(builder -> builder.proxy(javaProxy));
        }

        // 代理认证
        if (hasProxyAuth(proxy)) {
            customizers.add(builder -> builder.proxyAuthenticator(
                    com.anthropic.core.http.ProxyAuthenticator.basic(proxy.getUsername(), proxy.getPassword())));
        }

        // insecure SSL
        if (proxy != null && Boolean.TRUE.equals(proxy.getInsecure())) {
            customizers.add(builder -> applyInsecureSsl(builder));
        }

        // 调试日志
        if (Boolean.TRUE.equals(http.getWiretap())) {
            customizers.add(builder -> builder.interceptor(new LoggingInterceptor()));
            log.warn("Wiretap (debug logging) is ENABLED for provider {}. " +
                    "This may impact performance in production!", config.getId());
        }

        log.debug("Anthropic okhttp configured for provider {}: timeout={}ms, poolEnabled={}, maxConnectionsPerHost={}",
                config.getId(), http.getResponseTimeout(), http.getPoolEnabled(), http.getMaxConnectionsPerHost());
        return customizers;
    }

    /**
     * 构建 java.net.Proxy（用于 okhttp 代理）
     */
    private static java.net.Proxy createJavaProxy(ProxyConfig proxyConfig) {
        if (proxyConfig == null || !Boolean.TRUE.equals(proxyConfig.getEnabled())
                || proxyConfig.getHost() == null || proxyConfig.getPort() == null) {
            return null;
        }
        Proxy.Type type = "socks".equalsIgnoreCase(proxyConfig.getProtocol())
                ? Proxy.Type.SOCKS
                : Proxy.Type.HTTP;
        return new Proxy(type, new InetSocketAddress(proxyConfig.getHost(), proxyConfig.getPort()));
    }

    /**
     * 代理是否配置了用户名密码认证
     */
    private static boolean hasProxyAuth(ProxyConfig proxyConfig) {
        return proxyConfig != null
                && proxyConfig.getUsername() != null && !proxyConfig.getUsername().isEmpty()
                && proxyConfig.getPassword() != null && !proxyConfig.getPassword().isEmpty();
    }

    /**
     * 配置 insecure SSL（信任所有证书，关闭主机名校验），仅用于开发/测试环境
     */
    private static void applyInsecureSsl(SpringAiOpenAiHttpClient.Builder builder) {
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }};
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());
            builder.sslSocketFactory(sslContext.getSocketFactory());
            builder.trustManager((X509TrustManager) trustAll[0]);
            builder.hostnameVerifier((hostname, session) -> true);
        } catch (GeneralSecurityException e) {
            throw new RuntimeException("Failed to configure insecure SSL", e);
        }
    }

    /**
     * 配置 insecure SSL（Anthropic 变体，builder 类型不同）
     */
    private static void applyInsecureSsl(SpringAiAnthropicHttpClient.Builder builder) {
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }};
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());
            builder.sslSocketFactory(sslContext.getSocketFactory());
            builder.trustManager((X509TrustManager) trustAll[0]);
            builder.hostnameVerifier((hostname, session) -> true);
        } catch (GeneralSecurityException e) {
            throw new RuntimeException("Failed to configure insecure SSL", e);
        }
    }

    /**
     * 解析实际使用的 baseUrl（折算 completionsPath）
     *
     * <p>官方 SDK 固定向 {baseUrl}/chat/completions 发请求。1.x 的 completionsPath 是
     * baseUrl 之后到 /chat/completions 之间的路径段，这里将其折算进 baseUrl：
     * 例如 baseUrl=https://api.deepseek.com, completionsPath=/v1/chat/completions
     *  => 实际 baseUrl=https://api.deepseek.com/v1
     */
    private static String resolveBaseUrl(ProviderConfig config) {
        String baseUrl = config.getBaseUrl();
        String completionsPath = config.getCompletionsPath();
        if (completionsPath == null || completionsPath.isBlank()) {
            return baseUrl;
        }
        String path = completionsPath;
        if (path.endsWith("/chat/completions")) {
            path = path.substring(0, path.length() - "/chat/completions".length());
        }
        if (!path.endsWith("/") && !path.isEmpty()) {
            path = path + "/";
        }
        String normalizedBase = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
        return normalizedBase + path;
    }

    /**
     * MultiValueMap -> Map（SDK 自定义头需要）
     */
    private static Map<String, String> toSingleValueMap(org.springframework.util.MultiValueMap<String, String> headers) {
        return headers.toSingleValueMap();
    }

    /**
     * okhttp 调试日志拦截器（对应原 Reactor Netty wiretap）
     */
    private static class LoggingInterceptor implements okhttp3.Interceptor {
        @Override
        public okhttp3.Response intercept(Chain chain) throws java.io.IOException {
            okhttp3.Request request = chain.request();
            long start = System.nanoTime();
            okhttp3.Response response = chain.proceed(request);
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            log.warn("HTTP {} {} -> {} ({}ms)", request.method(), request.url(), response.code(), elapsedMs);
            return response;
        }
    }

    /**
     * 通用参数配置适配器接口
     */
    private interface ChatOptionsAdapter {
        void setTemperature(Double value);
        void setMaxTokens(Integer value);
        void setTopP(Double value);
    }

    /**
     * 应用通用的聊天选项配置
     * 提取公共的参数配置逻辑，避免重复代码
     */
    private void applyCommonChatOptions(ProviderConfig config, ChatOptionsAdapter adapter) {
        if (config.getExtraArg() != null) {
            // Temperature
            if (config.getExtraArg().containsKey("temperature")) {
                Object temp = config.getExtraArg().get("temperature");
                adapter.setTemperature(temp instanceof Number ? ((Number) temp).doubleValue() : 0.7);
            } else {
                adapter.setTemperature(0.7);
            }

            // MaxTokens
            if (config.getExtraArg().containsKey("maxTokens")) {
                Object maxTokens = config.getExtraArg().get("maxTokens");
                adapter.setMaxTokens(maxTokens instanceof Number ? ((Number) maxTokens).intValue() : null);
            }

            // TopP
            if (config.getExtraArg().containsKey("topP")) {
                Object topP = config.getExtraArg().get("topP");
                adapter.setTopP(topP instanceof Number ? ((Number) topP).doubleValue() : null);
            }
        } else {
            // 默认值
            adapter.setTemperature(0.7);
        }
    }

    /**
     * 创建自定义引擎
     */
    private AIEngine createCustomEngine(ProviderConfig config) {
        return new CustomAIEngine(
            config.getId(),
            config.getApiKey(),
            config.getBaseUrl(),
            config.getModel()
        );
    }
}
