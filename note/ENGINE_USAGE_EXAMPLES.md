# AI引擎使用示例

## 快速开始

### 1. 基础配置

```yaml
# application.yml
lightr:
  ai:
    providers:
      # 使用Spring AI引擎 (默认)
      - id: openai-gpt4
        type: openai
        apiKey: ${OPENAI_API_KEY}
        baseUrl: https://api.openai.com
        model: gpt-4
        enabled: true
        
      # 使用自定义引擎
      - id: deepseek-custom
        type: deepseek
        apiKey: ${DEEPSEEK_API_KEY}
        baseUrl: https://api.deepseek.com
        model: deepseek-chat
        extra:
          engineType: custom  # 指定使用自定义引擎
```

### 2. 注入和使用

```java
@Service
public class ChatService {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    public String chat(String providerId, String userMessage) {
        // 获取引擎
        AIEngine engine = engineRegistry.get(providerId)
            .orElseThrow(() -> new RuntimeException("Engine not found"));
        
        // 构建请求
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(
                ChatMessage.builder()
                    .role(MessageRole.USER)
                    .content(userMessage)
                    .build()
            ))
            .temperature(0.7)
            .maxTokens(2000)
            .build();
        
        // 调用引擎
        ChatMessage response = engine.chat(request).block();
        
        return response.getContent();
    }
}
```

---

## 场景示例

### 场景1: 多引擎对比

```java
@Service
public class AIComparisonService {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    /**
     * 同时调用多个引擎,对比结果
     */
    public Map<String, String> compareEngines(String prompt) {
        List<String> engineIds = List.of(
            "openai-gpt4",      // Spring AI引擎
            "deepseek-custom",  // 自定义引擎
            "claude-custom"     // 另一个自定义引擎
        );
        
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(ChatMessage.builder()
                .role(MessageRole.USER)
                .content(prompt)
                .build()))
            .build();
        
        // 并行调用所有引擎
        return Flux.fromIterable(engineIds)
            .flatMap(id -> engineRegistry.get(id)
                .map(engine -> engine.chat(request)
                    .map(response -> Map.entry(id, response.getContent())))
                .orElse(Mono.empty())
            )
            .collectMap(Map.Entry::getKey, Map.Entry::getValue)
            .block();
    }
}
```

### 场景2: 智能引擎选择

```java
@Service
public class SmartChatService {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    /**
     * 根据需求自动选择最合适的引擎
     */
    public String smartChat(String prompt, ChatRequirement requirement) {
        String engineId = selectBestEngine(requirement);
        
        AIEngine engine = engineRegistry.get(engineId)
            .orElseThrow(() -> new RuntimeException("No suitable engine found"));
        
        EngineChatRequest request = buildRequest(prompt, requirement);
        
        return engine.chat(request)
            .map(ChatMessage::getContent)
            .block();
    }
    
    private String selectBestEngine(ChatRequirement requirement) {
        if (requirement.needsVision()) {
            return "openai-gpt4";  // GPT-4 Vision
        } else if (requirement.needsCoding()) {
            return "deepseek-custom";  // DeepSeek擅长代码
        } else if (requirement.needsChinese()) {
            return "zhipu-custom";  // 国产模型中文更好
        } else {
            return "openai-gpt4";  // 默认
        }
    }
}
```

### 场景3: 流式响应

```java
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    /**
     * Server-Sent Events流式响应
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatStream(
            @RequestParam String engineId,
            @RequestParam String prompt) {
        
        AIEngine engine = engineRegistry.get(engineId)
            .orElseThrow(() -> new RuntimeException("Engine not found"));
        
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(ChatMessage.builder()
                .role(MessageRole.USER)
                .content(prompt)
                .build()))
            .stream(true)
            .build();
        
        return engine.chatStream(request)
            .map(chunk -> ServerSentEvent.<String>builder()
                .data(chunk)
                .build());
    }
}
```

### 场景4: 带工具调用

```java
@Service
public class ToolCallingService {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    public String chatWithTools(String prompt) {
        AIEngine engine = engineRegistry.get("openai-gpt4").orElseThrow();
        
        // 定义工具
        List<ToolDefinition> tools = List.of(
            ToolDefinition.builder()
                .name("get_weather")
                .description("获取指定城市的天气")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "city", Map.of("type", "string", "description", "城市名称")
                    )
                ))
                .build()
        );
        
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(ChatMessage.builder()
                .role(MessageRole.USER)
                .content(prompt)
                .build()))
            .tools(tools)
            .build();
        
        ChatMessage response = engine.chat(request).block();
        
        // 处理工具调用
        if (response.getToolCalls() != null) {
            // 执行工具,获取结果,继续对话
            return handleToolCalls(engine, response);
        }
        
        return response.getContent();
    }
    
    private String handleToolCalls(AIEngine engine, ChatMessage response) {
        // 工具调用处理逻辑
        return "工具调用结果";
    }
}
```

---

## 自定义引擎实现示例

### 示例1: 使用OpenAI官方SDK

```java
public class OpenAISDKEngine implements AIEngine {
    
    private final OpenAiService service;  // OpenAI官方SDK
    
    public OpenAISDKEngine(String apiKey) {
        this.service = new OpenAiService(apiKey);
    }
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        return Mono.fromCallable(() -> {
            // 构建OpenAI SDK请求
            List<com.theokanning.openai.completion.chat.ChatMessage> messages = 
                request.getMessages().stream()
                    .map(msg -> new com.theokanning.openai.completion.chat.ChatMessage(
                        msg.getRole().name().toLowerCase(),
                        msg.getContent()
                    ))
                    .collect(Collectors.toList());
            
            ChatCompletionRequest completionRequest = ChatCompletionRequest.builder()
                .model(request.getModel())
                .messages(messages)
                .temperature(request.getTemperature())
                .maxTokens(request.getMaxTokens())
                .build();
            
            // 调用SDK
            ChatCompletionResult result = service.createChatCompletion(completionRequest);
            String content = result.getChoices().get(0).getMessage().getContent();
            
            // 转换为统一格式
            return ChatMessage.builder()
                .id(result.getId())
                .role(MessageRole.ASSISTANT)
                .content(content)
                .createdAt(Instant.now())
                .build();
        });
    }
    
    @Override
    public String getType() {
        return "openai-sdk";
    }
}
```

### 示例2: 使用通义千问SDK

```java
public class QwenEngine implements AIEngine {
    
    private final Generation generation;  // 通义千问SDK
    
    public QwenEngine(String apiKey) {
        this.generation = new Generation();
    }
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        return Mono.fromCallable(() -> {
            // 构建通义千问请求
            List<Message> messages = request.getMessages().stream()
                .map(msg -> Message.builder()
                    .role(msg.getRole().name().toLowerCase())
                    .content(msg.getContent())
                    .build())
                .collect(Collectors.toList());
            
            GenerationParam param = GenerationParam.builder()
                .model(request.getModel())
                .messages(messages)
                .resultFormat(GenerationParam.ResultFormat.MESSAGE)
                .build();
            
            // 调用SDK
            GenerationResult result = generation.call(param);
            String content = result.getOutput().getChoices().get(0)
                .getMessage().getContent();
            
            // 转换为统一格式
            return ChatMessage.builder()
                .id(result.getRequestId())
                .role(MessageRole.ASSISTANT)
                .content(content)
                .createdAt(Instant.now())
                .build();
        });
    }
    
    @Override
    public String getType() {
        return "qwen";
    }
}
```

### 示例3: 纯HTTP调用

```java
public class HttpAPIEngine implements AIEngine {
    
    private final WebClient webClient;
    private final String apiKey;
    
    public HttpAPIEngine(String baseUrl, String apiKey) {
        this.webClient = WebClient.builder()
            .baseUrl(baseUrl)
            .build();
        this.apiKey = apiKey;
    }
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 构建请求JSON
        Map<String, Object> requestBody = Map.of(
            "model", request.getModel(),
            "messages", request.getMessages().stream()
                .map(msg -> Map.of(
                    "role", msg.getRole().name().toLowerCase(),
                    "content", msg.getContent()
                ))
                .collect(Collectors.toList()),
            "temperature", request.getTemperature(),
            "max_tokens", request.getMaxTokens()
        );
        
        // HTTP POST调用
        return webClient.post()
            .uri("/v1/chat/completions")
            .header("Authorization", "Bearer " + apiKey)
            .header("Content-Type", "application/json")
            .bodyValue(requestBody)
            .retrieve()
            .bodyToMono(Map.class)
            .map(response -> {
                // 解析响应
                Map<String, Object> choice = ((List<Map<String, Object>>) 
                    response.get("choices")).get(0);
                Map<String, Object> message = (Map<String, Object>) 
                    choice.get("message");
                String content = (String) message.get("content");
                
                // 转换为统一格式
                return ChatMessage.builder()
                    .id((String) response.get("id"))
                    .role(MessageRole.ASSISTANT)
                    .content(content)
                    .createdAt(Instant.now())
                    .build();
            });
    }
    
    @Override
    public Flux<String> chatStream(EngineChatRequest request) {
        // 类似,但设置stream=true并处理SSE响应
        Map<String, Object> requestBody = Map.of(
            "model", request.getModel(),
            "messages", convertMessages(request.getMessages()),
            "stream", true
        );
        
        return webClient.post()
            .uri("/v1/chat/completions")
            .header("Authorization", "Bearer " + apiKey)
            .bodyValue(requestBody)
            .retrieve()
            .bodyToFlux(String.class)
            .map(this::parseSSEChunk)
            .filter(chunk -> !chunk.equals("[DONE]"));
    }
    
    private String parseSSEChunk(String chunk) {
        // 解析SSE格式: data: {"choices":[{"delta":{"content":"xxx"}}]}
        // 提取content部分
        return chunk; // 简化示例
    }
}
```

---

## 引擎注册

### 方式1: 自动配置注册

```java
@Configuration
public class CustomEngineConfiguration {
    
    @Bean
    @ConditionalOnProperty(prefix = "lightr.ai.custom", name = "enabled", havingValue = "true")
    public AIEngine customEngine(
            @Value("${lightr.ai.custom.apiKey}") String apiKey,
            @Value("${lightr.ai.custom.baseUrl}") String baseUrl) {
        return new HttpAPIEngine(baseUrl, apiKey);
    }
    
    @Bean
    public CommandLineRunner registerCustomEngine(
            AIEngineRegistry registry,
            @Autowired(required = false) AIEngine customEngine) {
        return args -> {
            if (customEngine != null) {
                registry.register("custom-http", customEngine);
            }
        };
    }
}
```

### 方式2: 编程式注册

```java
@Service
public class EngineInitializer {
    
    @Autowired
    private AIEngineRegistry registry;
    
    @Autowired
    private AIEngineFactory factory;
    
    @PostConstruct
    public void initEngines() {
        // 从配置创建引擎
        List<ProviderConfig> configs = loadConfigs();
        
        for (ProviderConfig config : configs) {
            AIEngine engine = factory.createEngine(config);
            registry.register(config.getId(), engine);
        }
        
        // 手动创建特殊引擎
        AIEngine specialEngine = new CustomAIEngine("special", "key", "url", "model");
        registry.register("special-engine", specialEngine);
    }
}
```

---

## 测试

```java
@SpringBootTest
class AIEngineTest {
    
    @Autowired
    private AIEngineRegistry registry;
    
    @Test
    void testSpringAIEngine() {
        AIEngine engine = registry.get("openai-gpt4").orElseThrow();
        
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(ChatMessage.builder()
                .role(MessageRole.USER)
                .content("Hello!")
                .build()))
            .build();
        
        ChatMessage response = engine.chat(request).block();
        
        assertNotNull(response);
        assertNotNull(response.getContent());
        assertEquals(MessageRole.ASSISTANT, response.getRole());
    }
    
    @Test
    void testCustomEngine() {
        AIEngine engine = registry.get("custom-http").orElseThrow();
        
        assertTrue(engine.isAvailable());
        assertEquals("custom", engine.getType());
    }
    
    @Test
    void testStreamResponse() {
        AIEngine engine = registry.get("openai-gpt4").orElseThrow();
        
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(List.of(ChatMessage.builder()
                .role(MessageRole.USER)
                .content("Count to 10")
                .build()))
            .stream(true)
            .build();
        
        List<String> chunks = engine.chatStream(request)
            .collectList()
            .block();
        
        assertNotNull(chunks);
        assertFalse(chunks.isEmpty());
    }
}
```

---

## 总结

这个解耦架构的核心优势:

1. **框架无关**: 不绑定Spring AI
2. **易扩展**: 添加新引擎只需实现接口
3. **灵活选择**: 可以混合使用多种引擎
4. **统一接口**: 业务代码不需要关心底层实现
5. **便于测试**: 可以轻松mock引擎进行测试

无论是使用Spring AI、官方SDK、还是直接HTTP调用,都通过统一的`AIEngine`接口对外提供服务!
