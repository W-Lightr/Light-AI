# Light AI Retry 配置指南

## 问题说明

如果您遇到**分段返回内容**的问题（内容被分成多段显示），很可能是由于**多层重试机制叠加**导致的。

### 典型现象

```
用户输入: "你好"
返回结果: "你好你好，我是AI助手，我是AI助手"  ← 内容重复
```

或者：

```
第一段: "你好，我是"
[暂停]
第二段: "AI助手"
```

## 原因分析

可能存在三层重试机制：

1. **Spring AI 默认重试**：Spring AI 框架内置的重试机制
2. **Light AI Starter 的 RetryMiddleware**：框架中间件层的重试
3. **业务代码重试**：Controller/Service 中使用 `.retryWhen()` 的重试

当这些重试机制同时存在时，可能导致：
- 第一次请求失败返回部分内容
- 重试机制自动重试
- 第二次请求成功返回完整内容
- 两次内容合并显示，造成分段或重复

## 解决方案

### 方案一：禁用 Spring AI 默认重试（推荐）

在用户项目的 `application.yml` 中配置：

```yaml
spring:
  ai:
    retry:
      max-attempts: 1  # 禁用 Spring AI 自动重试
      
    openai:
      chat:
        options:
          max-retries: 0  # OpenAI 客户端不重试
          
    zhipuai:
      chat:
        options:
          max-retries: 0
```

### 方案二：统一使用业务层重试

**推荐做法**：只在 Controller 或 Service 层实现重试逻辑

#### 完整示例代码

```java
import org.springframework.ai.retry.TransientAiException;
import reactor.util.retry.Retry;
import java.time.Duration;

@Slf4j
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    
    @Autowired
    private LightAIClient aiClient;
    
    @PostMapping("/send")
    public Mono<Map<String, Object>> chat(@RequestBody ChatRequestDto dto) {
        log.info("收到聊天请求: {}", dto.getMessage());
        
        ChatRequest request = ChatRequest.builder()
                .providerId(dto.getProviderId())
                .messages(List.of(
                    ChatMessage.builder()
                        .role(MessageRole.USER)
                        .content(dto.getMessage())
                        .build()
                ))
                .build();
        
        return aiClient.chat(request)
                .map(response -> {
                    log.info("请求成功，响应长度: {}", response.getContent().length());
                    return Map.of(
                        "success", true,
                        "content", response.getContent(),
                        "timestamp", System.currentTimeMillis()
                    );
                })
                .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                    .filter(throwable -> throwable instanceof TransientAiException)
                    .doBeforeRetry(retrySignal -> 
                        log.warn("重试第 {} 次，原因: {}", 
                            retrySignal.totalRetries() + 1,
                            retrySignal.failure().getMessage())
                    )
                    .onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> 
                        new RuntimeException("服务暂时不可用，请稍后重试")
                    )
                )
                .doOnError(e -> log.error("请求失败", e))
                .onErrorResume(e -> Mono.just(Map.of(
                    "success", false,
                    "error", e.getMessage(),
                    "timestamp", System.currentTimeMillis()
                )));
    }
}
```

### 方案三：使用 Light AI 的中间件（可选）

如果您想在框架层面统一处理重试，可以配置 RetryMiddleware：

```java
@Configuration
public class LightAiConfig {
    
    @Bean
    public RetryMiddleware retryMiddleware() {
        RetryMiddleware middleware = new RetryMiddleware();
        middleware.setMaxAttempts(3);
        middleware.setBackoffDelay(Duration.ofSeconds(2));
        return middleware;
    }
    
    @Bean
    public MiddlewareManager<ChatMessage> middlewareManager(
            List<Middleware<ChatMessage>> middlewares) {
        MiddlewareManager<ChatMessage> manager = new MiddlewareManager<>();
        middlewares.forEach(manager::addMiddleware);
        return manager;
    }
}
```

但请确保**禁用 Spring AI 的默认重试**，避免重复。

## 最佳实践配置

### 推荐的完整配置

**application.yml:**

```yaml
spring:
  ai:
    # 禁用 Spring AI 默认重试
    retry:
      max-attempts: 1
      
    openai:
      api-key: ${OPENAI_API_KEY}
      base-url: https://api.openai.com
      chat:
        enabled: true
        options:
          model: gpt-4
          temperature: 0.7
          max-retries: 0  # 重要：禁用客户端重试

lightr:
  ai:
    enabled: true
    config:
      source: json
      file: classpath:ai-providers.json
      auto-init: true
```

**业务代码:**

```java
@Service
@Slf4j
public class ChatService {
    
    @Autowired
    private LightAIClient aiClient;
    
    /**
     * 带重试的聊天方法
     */
    public Mono<String> chatWithRetry(String providerId, String message) {
        return createChatRequest(providerId, message)
                .flatMap(request -> aiClient.chat(request))
                .map(ChatMessage::getContent)
                .retryWhen(createRetrySpec())
                .doOnSuccess(content -> 
                    log.info("Chat successful, length: {}", content.length()))
                .doOnError(e -> 
                    log.error("Chat failed after retries", e));
    }
    
    /**
     * 不重试的聊天方法（用于调试）
     */
    public Mono<String> chatNoRetry(String providerId, String message) {
        return createChatRequest(providerId, message)
                .flatMap(request -> aiClient.chat(request))
                .map(ChatMessage::getContent);
    }
    
    private Mono<ChatRequest> createChatRequest(String providerId, String message) {
        return Mono.fromSupplier(() -> ChatRequest.builder()
                .providerId(providerId)
                .messages(List.of(
                    ChatMessage.builder()
                        .role(MessageRole.USER)
                        .content(message)
                        .build()
                ))
                .build());
    }
    
    private Retry createRetrySpec() {
        return Retry.backoff(3, Duration.ofSeconds(2))
                .filter(throwable -> throwable instanceof TransientAiException)
                .doBeforeRetry(retrySignal -> 
                    log.warn("Retrying due to: {}", 
                        retrySignal.failure().getMessage()))
                .onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> 
                    new RuntimeException("Service unavailable after retries"));
    }
}
```

## 调试建议

### 1. 添加详细日志

```java
@PostMapping("/send")
public Mono<String> chat(@RequestBody String message) {
    log.info("=== 开始处理请求 ===");
    
    return aiClient.chat(request)
            .doOnSubscribe(s -> log.info("1. 订阅请求"))
            .doOnNext(response -> log.info("2. 收到响应: {}", 
                response.getContent().substring(0, Math.min(50, response.getContent().length()))))
            .doOnError(e -> log.error("3. 请求失败: {}", e.getMessage()))
            .doFinally(signal -> log.info("4. 请求完成: {}", signal))
            .map(ChatMessage::getContent);
}
```

### 2. 临时禁用所有重试

```java
@PostMapping("/send")
public Mono<String> chat(@RequestBody String message) {
    // 完全不重试，只记录错误
    return aiClient.chat(request)
            .map(ChatMessage::getContent)
            .timeout(Duration.ofSeconds(30))
            .doOnError(e -> log.error("Error without retry: {}", e.getMessage()))
            .onErrorReturn("服务暂时不可用");
}
```

如果禁用重试后不再分段，说明确实是重试机制导致的。

### 3. 检查重试次数

在日志中查找类似的模式：

```
[第1次] 请求 OpenAI API
[失败] 503 Service Overloaded
[第2次] 重试请求
[成功] 返回内容
[问题] 两次内容合并显示
```

## 不同场景的推荐配置

### 场景1：生产环境（高可用）

```yaml
spring:
  ai:
    retry:
      max-attempts: 1  # 禁用框架重试

# 业务代码
retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
    .filter(throwable -> throwable instanceof TransientAiException))
```

### 场景2：开发环境（调试）

```yaml
spring:
  ai:
    retry:
      max-attempts: 1  # 完全不重试

# 业务代码
.timeout(Duration.ofSeconds(30))
.onErrorReturn("Error: ...")  # 直接返回错误，不重试
```

### 场景3：对用户友好（带降级）

```java
public Mono<String> chatWithFallback(String message) {
    return aiClient.chat(createRequest("openai", message))
            .map(ChatMessage::getContent)
            .retryWhen(Retry.backoff(2, Duration.ofSeconds(1)))
            .onErrorResume(e -> {
                log.warn("OpenAI 失败，尝试备用 Provider");
                return aiClient.chat(createRequest("zhipu", message))
                        .map(ChatMessage::getContent);
            })
            .onErrorReturn("抱歉，所有AI服务暂时不可用，请稍后重试");
}
```

## 常见问题

### Q1: 为什么会分段返回？
**A**: 通常是因为多层重试机制叠加。第一次请求失败但返回了部分内容，重试后又返回了完整内容，导致显示时出现分段。

### Q2: 应该在哪一层实现重试？
**A**: 推荐只在业务层（Controller/Service）实现重试，这样更清晰、可控。

### Q3: 如何验证重试配置生效？
**A**: 
1. 添加详细日志
2. 临时制造一个必定失败的请求
3. 观察日志中的重试次数

### Q4: RetryMiddleware 和 .retryWhen() 的区别？
**A**: 
- **RetryMiddleware**: 框架层面，统一处理所有请求
- **.retryWhen()**: 业务层面，可针对特定场景定制

推荐使用 `.retryWhen()`，更灵活。

## 总结

1. ✅ **禁用 Spring AI 默认重试**：`spring.ai.retry.max-attempts: 1`
2. ✅ **统一在业务层重试**：使用 `.retryWhen(Retry.backoff(...))`
3. ✅ **添加详细日志**：便于排查问题
4. ✅ **避免多层重试叠加**：只在一个地方处理重试
5. ✅ **实现优雅降级**：重试失败后提供友好提示或备用方案

遵循这些原则，可以避免分段返回和内容重复的问题。
