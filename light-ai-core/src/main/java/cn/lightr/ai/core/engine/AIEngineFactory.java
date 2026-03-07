package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.config.ProxyConfig;
import cn.lightr.ai.core.engine.custom.CustomAIEngine;
import cn.lightr.ai.core.engine.springai.SpringAIEngine;
import io.netty.channel.ChannelOption;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.SimpleApiKey;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;
import org.springframework.ai.zhipuai.api.ZhiPuAiApi;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.api.AnthropicApi;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.http.client.ReactorClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;
import reactor.netty.transport.ProxyProvider;

import javax.net.ssl.SSLException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * AI引擎工厂
 * 根据配置创建对应的AI引擎实例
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
            case "zhipu":
            case "zhipuai":
                return createZhipuCompatibleModel(config);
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
     */
    private ChatModel createOpenAiCompatibleModel(ProviderConfig config) {
        // 创建OpenAiApi实例，配置API Key和Base URL
        OpenAiApi.Builder apiBuilder = OpenAiApi.builder();
        apiBuilder.apiKey(new SimpleApiKey(config.getApiKey()));
        apiBuilder.baseUrl(config.getBaseUrl());
        //completionsPath
        if (config.getCompletionsPath() != null && !config.getCompletionsPath().isBlank()) {
            apiBuilder.completionsPath(config.getCompletionsPath());
        }
        // 添加自定义请求头
        apiBuilder.headers(config.getHeaders());

        // 设置配置了代理和超时的 WebClient（流式请求）
        apiBuilder.webClientBuilder(createConfiguredWebClientBuilder(config));

        // 设置配置了代理和超时的 RestClient（非流式请求）
        apiBuilder.restClientBuilder(createConfiguredRestClientBuilder(config));

        OpenAiApi api = apiBuilder.build();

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

        // 使用Builder模式创建OpenAiChatModel
        return OpenAiChatModel.builder()
            .openAiApi(api)
            .defaultOptions(options)
            .build();
    }
    /**
     * 创建智谱AI兼容的模型
     */
    private ChatModel createZhipuCompatibleModel(ProviderConfig config) {
        // 创建ZhiPuAiApi实例，配置API Key
        ZhiPuAiApi.Builder apiBuilder = ZhiPuAiApi.builder();
        apiBuilder.apiKey(config.getApiKey());
        apiBuilder.baseUrl(config.getBaseUrl());
        //completionsPath
        if (config.getCompletionsPath() != null && !config.getCompletionsPath().isBlank()) {
            apiBuilder.completionsPath(config.getCompletionsPath());
        }

        // 设置配置了代理和超时的 WebClient（流式请求）
        apiBuilder.webClientBuilder(createConfiguredWebClientBuilder(config));

        // 设置配置了代理和超时的 RestClient（非流式请求）
        apiBuilder.restClientBuilder(createConfiguredRestClientBuilder(config));

        ZhiPuAiApi api = apiBuilder.build();

        // 配置Chat Options
        ZhiPuAiChatOptions.Builder optionsBuilder = ZhiPuAiChatOptions.builder()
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

        // 智谱AI特有参数
        if (config.getExtraArg() != null) {
            if (config.getExtraArg().containsKey("requestId")) {
                optionsBuilder.requestId((String) config.getExtraArg().get("requestId"));
            }

            if (config.getExtraArg().containsKey("doSample")) {
                Object doSample = config.getExtraArg().get("doSample");
                optionsBuilder.doSample(doSample instanceof Boolean ? (Boolean) doSample : null);
            }
        }

        ZhiPuAiChatOptions options = optionsBuilder.build();

        // 使用Builder模式创建ZhiPuAiChatModel
        return new ZhiPuAiChatModel(api, options);
    }

    /**
     * 创建Anthropic兼容的模型
     * 支持Claude系列模型
     */
    private ChatModel createAnthropicModel(ProviderConfig config) {
        // 创建AnthropicApi实例，配置API Key和Base URL
        AnthropicApi.Builder apiBuilder = AnthropicApi.builder();
        apiBuilder.apiKey(config.getApiKey());

        // 如果配置了自定义baseUrl，则使用自定义URL
        if (config.getBaseUrl() != null && !config.getBaseUrl().isBlank()) {
            apiBuilder.baseUrl(config.getBaseUrl());
        }

        // 添加自定义请求头
        // if (config.getHeaders() != null && !config.getHeaders().isEmpty()) {
        //     apiBuilder..headers(config.getHeaders());
        // }

        // 设置配置了代理和超时的 WebClient（流式请求）
        apiBuilder.webClientBuilder(createConfiguredWebClientBuilder(config));

        // 设置配置了代理和超时的 RestClient（非流式请求）
        apiBuilder.restClientBuilder(createConfiguredRestClientBuilder(config));

        AnthropicApi api = apiBuilder.build();

        // 配置Chat Options
        AnthropicChatOptions.Builder optionsBuilder = AnthropicChatOptions.builder()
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

        // 使用Builder模式创建AnthropicChatModel
        return AnthropicChatModel.builder()
            .anthropicApi(api)
            .defaultOptions(options)
            .build();
    }

    /**
     * 创建配置了代理、超时、连接池和SSL的 Reactor Netty HttpClient（生产级配置）
     * WebClient 和 RestClient 共用此方法，避免代码重复
     */
    private HttpClient createConfiguredHttpClient(ProviderConfig config) {
        ProviderConfig.HttpClientConfig httpConfig = config.getHttpClient();

        // 创建连接池（如果启用）
        HttpClient httpClient;
        if (Boolean.TRUE.equals(httpConfig.getPoolEnabled())) {
            ConnectionProvider connectionProvider = ConnectionProvider.builder(config.getId() + "-pool")
                .maxConnections(httpConfig.getMaxConnections())
                .maxIdleTime(httpConfig.getMaxIdleTime() != null ?
                    Duration.ofMillis(httpConfig.getMaxIdleTime()) : Duration.ZERO)
                .maxLifeTime(httpConfig.getMaxLifeTime() != null ?
                    Duration.ofMillis(httpConfig.getMaxLifeTime()) : Duration.ZERO)
                .pendingAcquireTimeout(Duration.ofMillis(httpConfig.getPendingAcquireTimeout()))
                .pendingAcquireMaxCount(httpConfig.getMaxPendingAcquires())
                .evictInBackground(Duration.ofMillis(httpConfig.getEvictionInterval()))
                .metrics(Boolean.TRUE.equals(httpConfig.getMetricsEnabled()))
                .build();

            httpClient = HttpClient.create(connectionProvider);
            log.debug("Connection pool enabled for provider {}: maxConnections={}, maxPerHost={}",
                config.getId(), httpConfig.getMaxConnections(), httpConfig.getMaxConnectionsPerHost());
        } else {
            httpClient = HttpClient.create();
            log.debug("Connection pool disabled for provider {}", config.getId());
        }

        // 配置连接超时
        httpClient = httpClient.option(ChannelOption.CONNECT_TIMEOUT_MILLIS, httpConfig.getConnectTimeout());

        // 配置 TCP 选项
        if (Boolean.TRUE.equals(httpConfig.getKeepAlive())) {
            httpClient = httpClient.option(ChannelOption.SO_KEEPALIVE, true);
        }
        if (Boolean.TRUE.equals(httpConfig.getTcpNoDelay())) {
            httpClient = httpClient.option(ChannelOption.TCP_NODELAY, true);
        }

        // 配置读写超时
        httpClient = httpClient.doOnConnected(conn -> {
            conn.addHandlerLast(new ReadTimeoutHandler(httpConfig.getReadTimeout(), TimeUnit.MILLISECONDS));
            conn.addHandlerLast(new WriteTimeoutHandler(httpConfig.getWriteTimeout(), TimeUnit.MILLISECONDS));
        });

        // 配置响应超时
        httpClient = httpClient.responseTimeout(Duration.ofMillis(httpConfig.getResponseTimeout()));

        // 配置代理
        ProxyConfig proxyConfig = config.getProxy();
        if (proxyConfig != null && Boolean.TRUE.equals(proxyConfig.getEnabled())) {
            log.debug("Configuring proxy for provider {}: {}:{}",
                config.getId(), proxyConfig.getHost(), proxyConfig.getPort());

            final String username = proxyConfig.getUsername();
            final String password = proxyConfig.getPassword();

            httpClient = httpClient.proxy(proxy -> {
                ProxyProvider.Proxy proxyType = "http".equalsIgnoreCase(proxyConfig.getProtocol())
                    ? ProxyProvider.Proxy.HTTP
                    : ProxyProvider.Proxy.SOCKS5;

                ProxyProvider.Builder builder = proxy.type(proxyType)
                     .host(proxyConfig.getHost())
                     .port(proxyConfig.getPort());

                // 配置代理认证（如果提供了用户名和密码）
                if (username != null && !username.isEmpty() && password != null && !password.isEmpty()) {
                    builder.username(username).password(s -> password);
                }
            });
        }

        // 配置 SSL（insecure 模式）
        if (proxyConfig != null && Boolean.TRUE.equals(proxyConfig.getInsecure())) {
            log.warn("SSL certificate verification is DISABLED for provider {}. " +
                    "This should ONLY be used in development/testing environments!", config.getId());

            try {
                SslContext sslContext = SslContextBuilder
                    .forClient()
                    .trustManager(InsecureTrustManagerFactory.INSTANCE)
                    .build();

                httpClient = httpClient.secure(sslSpec -> sslSpec.sslContext(sslContext));
            } catch (SSLException e) {
                log.error("Failed to create insecure SSL context for provider {}", config.getId(), e);
                throw new RuntimeException("Failed to configure insecure SSL", e);
            }
        }

        // 配置 HTTP/2（如果启用）
        if (Boolean.TRUE.equals(httpConfig.getHttp2Enabled())) {
            httpClient = httpClient.protocol(reactor.netty.http.HttpProtocol.H2);
            log.debug("HTTP/2 enabled for provider {}", config.getId());
        }

        // 配置请求压缩
        if (Boolean.TRUE.equals(httpConfig.getCompress())) {
            httpClient = httpClient.compress(true);
        }

        // 配置重定向跟随
        if (Boolean.TRUE.equals(httpConfig.getFollowRedirect())) {
            httpClient = httpClient.followRedirect(true);
        }

        // 配置 Wiretap（调试日志）
        if (Boolean.TRUE.equals(httpConfig.getWiretap())) {
            httpClient = httpClient.wiretap(true);
            log.warn("Wiretap (debug logging) is ENABLED for provider {}. " +
                    "This may impact performance in production!", config.getId());
        }

        log.debug("Reactor Netty HttpClient configured for provider {}: connectTimeout={}ms, " +
                "readTimeout={}ms, writeTimeout={}ms, responseTimeout={}ms, poolEnabled={}, maxConnections={}",
                config.getId(), httpConfig.getConnectTimeout(), httpConfig.getReadTimeout(),
                httpConfig.getWriteTimeout(), httpConfig.getResponseTimeout(),
                httpConfig.getPoolEnabled(), httpConfig.getMaxConnections());

        return httpClient;
    }

    /**
     * 创建配置了代理、超时的 WebClient.Builder（用于流式请求）
     */
    private WebClient.Builder createConfiguredWebClientBuilder(ProviderConfig config) {
        HttpClient httpClient = createConfiguredHttpClient(config);
        return WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(httpClient));
    }

    /**
     * 创建配置了代理、超时的 RestClient.Builder（用于非流式请求）
     */
    private RestClient.Builder createConfiguredRestClientBuilder(ProviderConfig config) {
        HttpClient httpClient = createConfiguredHttpClient(config);
        ReactorClientHttpRequestFactory requestFactory = new ReactorClientHttpRequestFactory(httpClient);
        return RestClient.builder()
            .requestFactory(requestFactory);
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
