package cn.lightr.ai.core.engine.custom;

import cn.lightr.ai.core.constants.StringConstants;
import cn.lightr.ai.core.engine.AIEngine;
import cn.lightr.ai.core.engine.EngineChatRequest;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.MessageRole;
import cn.lightr.ai.core.message.StreamChunk;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

/**
 * 自定义AI引擎示例
 * 展示如何实现自己的AI引擎,不依赖Spring AI
 *
 * 可以基于:
 * - 原生OpenAI SDK
 * - Azure OpenAI SDK
 * - 国内大模型SDK (通义千问、文心一言等)
 * - 自研模型
 * - HTTP客户端直接调用API
 *
 * @author Lightr
 */
@Slf4j
public class CustomAIEngine implements AIEngine {

    private final String name;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private volatile boolean initialized = false;

    // 这里可以是任何HTTP客户端: OkHttp, RestTemplate, WebClient等
    // private final HttpClient httpClient;

    public CustomAIEngine(String name, String apiKey, String baseUrl, String model) {
        this.name = name;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getType() {
        return "custom";
    }

    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        return Mono.defer(() -> {
            if (!initialized) {
                return Mono.error(new IllegalStateException("Engine not initialized"));
            }

            try {
                log.debug("Custom engine processing request: {}", request.getMessages().size());

                // 这里实现你自己的逻辑:
                // 1. 构建请求体 (JSON)
                // 2. 调用API (HTTP POST)
                // 3. 解析响应
                // 4. 转换为 ChatMessage（OpenAI 格式）

                String responseContent = callCustomAPI(request);

                // 生成唯一ID
                String messageId = "chatcmpl-" + UUID.randomUUID().toString().substring(0, 8);
                String modelName = request.getModel() != null ? request.getModel() : model;

                // 使用 createResponse 方法创建 OpenAI 格式响应
                ChatMessage response = ChatMessage.createResponse(
                        messageId,
                        modelName,
                        MessageRole.ASSISTANT.getValue(),
                        responseContent,
                        StringConstants.FinishReason.STOP,
                        null  // 如果你的API返回了usage信息，可以在这里设置
                );

                return Mono.just(response);

            } catch (Exception e) {
                log.error("Custom engine error", e);
                return Mono.error(e);
            }
        });
    }

    @Override
    public Flux<StreamChunk> chatStream(EngineChatRequest request) {
        return Flux.defer(() -> {
            if (!initialized) {
                return Flux.error(new IllegalStateException("Engine not initialized"));
            }

            try {
                log.debug("Custom engine processing stream request");

                // 这里实现流式响应:
                // 1. 构建请求体 (stream=true)
                // 2. 建立SSE连接或WebSocket连接
                // 3. 逐块返回数据

                return callCustomAPIStream(request);

            } catch (Exception e) {
                log.error("Custom engine stream error", e);
                return Flux.error(e);
            }
        });
    }

    @Override
    public boolean isAvailable() {
        return initialized && apiKey != null && !apiKey.isEmpty();
    }

    @Override
    public void initialize() {
        if (!initialized) {
            log.debug("Initializing Custom AI Engine: {}", name);

            // 这里可以做初始化工作:
            // - 验证API Key
            // - 建立连接池
            // - 预热模型

            initialized = true;
            log.debug("Custom AI Engine initialized successfully");
        }
    }

    @Override
    public void shutdown() {
        if (initialized) {
            log.debug("Shutting down Custom AI Engine: {}", name);

            // 清理资源:
            // - 关闭连接
            // - 释放资源

            initialized = false;
        }
    }

    /**
     * 调用自定义API
     * 这里只是示例,实际实现需要根据具体API文档
     */
    private String callCustomAPI(EngineChatRequest request) {
        // 示例实现:
        //
        // 1. 构建请求JSON:
        // {
        //   "model": "your-model",
        //   "messages": [...],
        //   "temperature": 0.7,
        //   "max_tokens": 2000
        // }
        //
        // 2. 发送HTTP POST请求:
        // HttpResponse response = httpClient.post(baseUrl + "/chat/completions")
        //     .header("Authorization", "Bearer " + apiKey)
        //     .body(requestJson)
        //     .execute();
        //
        // 3. 解析响应:
        // JsonNode jsonResponse = objectMapper.readTree(response.body());
        // String content = jsonResponse.get("choices").get(0).get("message").get("content").asText();
        //
        // return content;

        // 示例返回
        return "This is a response from custom AI engine: " + name;
    }

    /**
     * 流式调用自定义API
     */
    private Flux<StreamChunk> callCustomAPIStream(EngineChatRequest request) {
        // 示例实现:
        //
        // return webClient.post()
        //     .uri(baseUrl + "/chat/completions")
        //     .header("Authorization", "Bearer " + apiKey)
        //     .body(BodyInserters.fromValue(requestJson))
        //     .retrieve()
        //     .bodyToFlux(String.class)
        //     .map(this::parseSSEChunk);

        // 生成唯一 ID 和模型名称
        String streamId = "chatcmpl-" + UUID.randomUUID().toString().substring(0, 8);
        String modelName = request.getModel() != null ? request.getModel() : model;

        // 示例返回 - 使用 OpenAI 格式的 StreamChunk
        return Flux.just("Custom ", "AI ", "stream ", "response")
            .index()
            .map(tuple -> StreamChunk.content(
                streamId,
                modelName,
                tuple.getT2(),  // content
                tuple.getT1().intValue()  // index
            ))
            .concatWith(Flux.just(
                StreamChunk.done(streamId, modelName, StringConstants.FinishReason.STOP, null)
            ));
    }
}
