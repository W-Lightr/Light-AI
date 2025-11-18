# Light AI 错误处理指南

## 常见错误类型

### 1. TransientAiException - 临时性错误

#### 错误信息
```
org.springframework.ai.retry.TransientAiException: 503 - {"error":{"message":"The model is overloaded. Please try again later.","type":"upstream_error","param":"","code":503}}
```

#### 原因
- OpenAI API 服务器过载
- 请求频率过高
- 模型暂时不可用

#### 解决方案

**方案一：在 Controller 中处理异常**

```java
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    
    @Autowired
    private LightAIClient aiClient;
    
    @PostMapping("/send")
    public Mono<Map<String, Object>> chat(@RequestBody String message) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(
                    ChatMessage.builder()
                        .role(MessageRole.USER)
                        .content(message)
                        .build()
                ))
                .build();
        
        return aiClient.chat(request)
                .map(response -> Map.of(
                    "success", true,
                    "content", response.getContent()
                ))
                .onErrorResume(TransientAiException.class, e -> {
                    // 处理临时性错误
                    return Mono.just(Map.of(
                        "success", false,
                        "error", "服务暂时不可用，请稍后重试",
                        "code", "SERVICE_OVERLOADED"
                    ));
                })
                .onErrorResume(Exception.class, e -> {
                    // 处理其他错误
                    return Mono.just(Map.of(
                        "success", false,
                        "error", "请求失败：" + e.getMessage(),
                        "code", "UNKNOWN_ERROR"
                    ));
                });
    }
}
```

**方案二：全局异常处理器**

```java
@RestControllerAdvice
public class GlobalExceptionHandler {
    
    @ExceptionHandler(TransientAiException.class)
    public ResponseEntity<Map<String, Object>> handleTransientAiException(
            TransientAiException e) {
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);
        response.put("error", "AI服务暂时不可用，请稍后重试");
        response.put("code", "SERVICE_OVERLOADED");
        response.put("message", e.getMessage());
        
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(response);
    }
    
    @ExceptionHandler(NonTransientAiException.class)
    public ResponseEntity<Map<String, Object>> handleNonTransientAiException(
            NonTransientAiException e) {
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);
        response.put("error", "AI服务错误");
        response.put("code", "AI_ERROR");
        response.put("message", e.getMessage());
        
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(response);
    }
    
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGenericException(
            Exception e) {
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);
        response.put("error", "系统错误");
        response.put("code", "INTERNAL_ERROR");
        response.put("message", e.getMessage());
        
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(response);
    }
}
```

**方案三：使用重试机制**

```java
@PostMapping("/send")
public Mono<String> chat(@RequestBody String message) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(
                ChatMessage.builder()
                    .role(MessageRole.USER)
                    .content(message)
                    .build()
            ))
            .build();
    
    return aiClient.chat(request)
            .map(ChatMessage::getContent)
            .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                .filter(throwable -> throwable instanceof TransientAiException)
                .onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> 
                    new RuntimeException("服务暂时不可用，请稍后重试")));
}
```

### 2. 配置错误

#### 错误信息
```
Provider not found: openai
```

#### 原因
- Provider ID 不存在
- 配置文件加载失败
- Provider 被禁用

#### 解决方案

```java
@PostMapping("/send")
public Mono<Map<String, Object>> chat(@RequestBody ChatRequestDto dto) {
    // 检查 Provider 是否可用
    if (!aiClient.isProviderAvailable(dto.getProviderId())) {
        return Mono.just(Map.of(
            "success", false,
            "error", "Provider不可用: " + dto.getProviderId(),
            "availableProviders", aiClient.getAvailableProviders()
        ));
    }
    
    // 正常处理
    ChatRequest request = ChatRequest.builder()
            .providerId(dto.getProviderId())
            .messages(dto.getMessages())
            .build();
    
    return aiClient.chat(request)
            .map(response -> Map.of(
                "success", true,
                "content", response.getContent()
            ));
}
```

### 3. API Key 错误

#### 错误信息
```
401 Unauthorized - Invalid API key
```

#### 原因
- API Key 错误或过期
- API Key 配置格式不正确

#### 解决方案

1. 检查配置文件中的 API Key
2. 确认 API Key 格式正确（OpenAI: `sk-...`）
3. 验证 API Key 是否有效

```yaml
lightr:
  ai:
    providers:
      - id: openai
        api-key: ${OPENAI_API_KEY}  # 使用环境变量
```

## 最佳实践

### 1. 统一响应格式

```java
@Data
@Builder
public class ApiResponse<T> {
    private boolean success;
    private T data;
    private String error;
    private String code;
    private long timestamp;
    
    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .data(data)
                .timestamp(System.currentTimeMillis())
                .build();
    }
    
    public static <T> ApiResponse<T> error(String error, String code) {
        return ApiResponse.<T>builder()
                .success(false)
                .error(error)
                .code(code)
                .timestamp(System.currentTimeMillis())
                .build();
    }
}
```

### 2. 优雅降级

```java
@Service
public class ChatService {
    
    @Autowired
    private LightAIClient aiClient;
    
    public Mono<String> chatWithFallback(String message) {
        return aiClient.chat(createRequest("openai", message))
                .map(ChatMessage::getContent)
                .onErrorResume(e -> {
                    log.warn("OpenAI失败，尝试备用Provider", e);
                    // 尝试使用备用 Provider
                    return aiClient.chat(createRequest("zhipu", message))
                            .map(ChatMessage::getContent);
                })
                .onErrorResume(e -> {
                    log.error("所有Provider都失败", e);
                    // 返回默认响应
                    return Mono.just("抱歉，服务暂时不可用，请稍后重试");
                });
    }
    
    private ChatRequest createRequest(String providerId, String message) {
        return ChatRequest.builder()
                .providerId(providerId)
                .messages(List.of(
                    ChatMessage.builder()
                        .role(MessageRole.USER)
                        .content(message)
                        .build()
                ))
                .build();
    }
}
```

### 3. 请求限流

```java
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    
    private final RateLimiter rateLimiter = RateLimiter.create(10.0); // 10 QPS
    
    @PostMapping("/send")
    public Mono<ApiResponse<String>> chat(@RequestBody String message) {
        // 检查限流
        if (!rateLimiter.tryAcquire()) {
            return Mono.just(ApiResponse.error(
                "请求过于频繁，请稍后重试", 
                "RATE_LIMIT_EXCEEDED"
            ));
        }
        
        // 正常处理
        return processChat(message);
    }
}
```

### 4. 超时控制

```java
@PostMapping("/send")
public Mono<String> chat(@RequestBody String message) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(
                ChatMessage.builder()
                    .role(MessageRole.USER)
                    .content(message)
                    .build()
            ))
            .build();
    
    return aiClient.chat(request)
            .map(ChatMessage::getContent)
            .timeout(Duration.ofSeconds(30))  // 30秒超时
            .onErrorResume(TimeoutException.class, e -> 
                Mono.just("请求超时，请稍后重试"));
}
```

## 监控和日志

### 1. 添加日志

```java
@Slf4j
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    
    @PostMapping("/send")
    public Mono<String> chat(@RequestBody String message) {
        log.info("收到聊天请求: {}", message);
        
        return aiClient.chat(request)
                .map(ChatMessage::getContent)
                .doOnSuccess(response -> 
                    log.info("请求成功，响应长度: {}", response.length()))
                .doOnError(e -> 
                    log.error("请求失败", e));
    }
}
```

### 2. 监控指标

```java
@Service
public class ChatMetrics {
    
    private final Counter requestCounter;
    private final Counter errorCounter;
    private final Timer responseTimer;
    
    public ChatMetrics(MeterRegistry registry) {
        this.requestCounter = registry.counter("chat.requests.total");
        this.errorCounter = registry.counter("chat.errors.total");
        this.responseTimer = registry.timer("chat.response.time");
    }
    
    public Mono<String> monitoredChat(ChatRequest request) {
        requestCounter.increment();
        
        return Timer.Sample.start()
                .record(() -> aiClient.chat(request)
                    .map(ChatMessage::getContent)
                    .doOnError(e -> errorCounter.increment())
                    .doFinally(signal -> 
                        responseTimer.record(Duration.ofMillis(...))));
    }
}
```

## 错误码定义

| 错误码 | 说明 | HTTP状态码 |
|--------|------|-----------|
| `SERVICE_OVERLOADED` | 服务过载 | 503 |
| `PROVIDER_NOT_FOUND` | Provider不存在 | 404 |
| `INVALID_API_KEY` | API Key无效 | 401 |
| `RATE_LIMIT_EXCEEDED` | 超过速率限制 | 429 |
| `REQUEST_TIMEOUT` | 请求超时 | 408 |
| `UNKNOWN_ERROR` | 未知错误 | 500 |

## 总结

1. **503错误是正常的业务异常**，表示OpenAI服务暂时不可用
2. 使用**重试机制**和**优雅降级**提升用户体验
3. 实现**全局异常处理器**统一错误响应格式
4. 添加**限流**和**超时控制**保护系统
5. 完善**日志**和**监控**便于问题排查
