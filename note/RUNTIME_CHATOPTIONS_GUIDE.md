# 运行时 ChatOptions 覆盖指南

## 概述

Spring AI 的 `Prompt` 构造函数支持传入 `ChatOptions` 参数，允许在运行时覆盖模型的默认配置。我们的实现通过 `ChatOptionsBuilder` 支持不同 AI 提供商的 ChatOptions，实现了灵活的参数覆盖机制。

## 架构设计

### 1. 核心组件

```
EngineChatRequest (统一请求格式)
        ↓
ChatOptionsBuilder (构建器)
        ↓
具体的ChatOptions (OpenAI/ZhiPu/Anthropic等)
        ↓
Prompt (messages + options)
        ↓
ChatModel.call()
```

### 2. 关键类

#### ChatOptionsBuilder
```java
public class ChatOptionsBuilder {
    public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
        // 根据ChatModel类型选择对应的ChatOptions实现
        if (chatModel instanceof OpenAiChatModel) {
            return buildOpenAiChatOptions(request);
        }
        // 支持其他类型...
    }
}
```

#### SpringAIEngine（修改后）
```java
@Override
public Mono<ChatMessage> chat(EngineChatRequest request) {
    List<Message> messages = convertToSpringAIMessages(request);
    
    // 构建运行时ChatOptions
    ChatOptions runtimeOptions = chatOptionsBuilder.buildChatOptions(chatModel, request);
    
    // 创建Prompt，传入options
    Prompt prompt = new Prompt(messages, runtimeOptions);
    
    return Mono.fromCallable(() -> chatClient.prompt(prompt).call().chatResponse())
        .map(this::convertToChatMessage);
}
```

## 支持的参数

### 通用参数（所有提供商）

| 参数 | 类型 | 说明 | 示例 |
|------|------|------|------|
| `model` | String | 模型名称（运行时切换模型） | `gpt-4-turbo` |
| `temperature` | Double | 温度参数 (0.0-2.0) | `0.7` |
| `maxTokens` | Integer | 最大生成Token数 | `2000` |
| `topP` | Double | 核采样参数 (0.0-1.0) | `1.0` |
| `frequencyPenalty` | Double | 频率惩罚 (-2.0-2.0) | `0.0` |
| `presencePenalty` | Double | 存在惩罚 (-2.0-2.0) | `0.0` |
| `stop` | List<String> | 停止序列 | `["END"]` |
| `user` | String | 用户标识 | `user-123` |

### OpenAI 特有参数

```java
OpenAiChatOptions.builder()
    .model("gpt-4")
    .temperature(0.7)
    .maxTokens(2000)
    .topP(1.0)
    .frequencyPenalty(0.0)
    .presencePenalty(0.0)
    .stop(List.of("END"))
    .user("user-123")
    .extraBody(Map.of("custom_param", "value"))
    .build();
```

### 智谱AI 特有参数

```java
ZhiPuAiChatOptions.builder()
    .withModel("glm-4")
    .withTemperature(0.95f)
    .withMaxTokens(2000)
    .withTopP(0.7f)
    .build();
```

## 使用场景

### 场景1：运行时切换模型

```java
// 配置中默认使用 gpt-4
ProviderConfig config = new ProviderConfig();
config.setModel("gpt-4");

// 运行时临时使用 gpt-4-turbo
EngineChatRequest request = EngineChatRequest.builder()
    .messages(messages)
    .model("gpt-4-turbo")  // 覆盖默认模型
    .build();

Mono<ChatMessage> response = engine.chat(request);
```

**实际效果**：
- 不修改配置文件
- 不重启应用
- 临时使用不同模型

### 场景2：动态调整温度参数

```java
// A/B测试：测试不同温度的效果
public void testTemperatures() {
    List<Double> temperatures = List.of(0.3, 0.7, 1.0);
    
    for (Double temp : temperatures) {
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(messages)
            .temperature(temp)  // 动态调整
            .build();
        
        ChatMessage response = engine.chat(request).block();
        log.info("Temperature {}: {}", temp, response.getContent());
    }
}
```

### 场景3：不同用户不同参数

```java
// 普通用户：限制Token数量
EngineChatRequest normalUserRequest = EngineChatRequest.builder()
    .messages(messages)
    .maxTokens(1000)  // 普通用户限制
    .user("normal-user-123")
    .build();

// VIP用户：更大的Token限制
EngineChatRequest vipUserRequest = EngineChatRequest.builder()
    .messages(messages)
    .maxTokens(4000)  // VIP用户更多
    .temperature(0.5)  // VIP可以自定义温度
    .user("vip-user-456")
    .build();
```

### 场景4：流式输出控制

```java
// 短回复场景
EngineChatRequest shortRequest = EngineChatRequest.builder()
    .messages(messages)
    .maxTokens(100)
    .stop(List.of("\n\n"))  // 遇到空行停止
    .build();

Flux<String> stream = engine.chatStream(shortRequest);
```

### 场景5：多轮对话参数优化

```java
// 第一轮：创意生成（高温度）
EngineChatRequest round1 = EngineChatRequest.builder()
    .messages(List.of(new ChatMessage("user", "给我一些创意")))
    .temperature(1.2)  // 高温度，更有创意
    .build();

// 第二轮：总结精炼（低温度）
EngineChatRequest round2 = EngineChatRequest.builder()
    .messages(conversationHistory)
    .temperature(0.3)  // 低温度，更准确
    .build();
```

## 参数优先级

```
运行时参数 (EngineChatRequest)
    ↓ 覆盖
默认配置 (ProviderConfig.extra)
    ↓ 覆盖
系统默认值 (ChatOptionsBuilder)
```

### 示例

```json
// ProviderConfig (ai-providers.json)
{
  "id": "openai-gpt4",
  "model": "gpt-4",
  "extra": {
    "temperature": 0.7,
    "maxTokens": 2000
  }
}
```

```java
// 运行时覆盖
EngineChatRequest request = EngineChatRequest.builder()
    .temperature(1.0)  // 覆盖默认的0.7
    .maxTokens(3000)   // 覆盖默认的2000
    .build();

// 最终生效的参数：
// temperature: 1.0 (运行时)
// maxTokens: 3000 (运行时)
```

## 扩展支持其他AI提供商

### 添加智谱AI支持

```java
// 1. 在 ChatOptionsBuilder 中添加方法
private ChatOptions buildZhiPuAiChatOptions(EngineChatRequest request) {
    ZhiPuAiChatOptions.Builder builder = ZhiPuAiChatOptions.builder();
    
    if (request.getModel() != null) {
        builder.withModel(request.getModel());
    }
    
    if (request.getTemperature() != null) {
        builder.withTemperature(request.getTemperature().floatValue());
    }
    
    if (request.getMaxTokens() != null) {
        builder.withMaxTokens(request.getMaxTokens());
    }
    
    return builder.build();
}

// 2. 在 buildChatOptions 中添加判断
public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
    if (chatModel instanceof ZhiPuAiChatModel) {
        return buildZhiPuAiChatOptions(request);
    }
    // ... 其他类型
}
```

### 添加 Anthropic (Claude) 支持

```java
private ChatOptions buildAnthropicChatOptions(EngineChatRequest request) {
    AnthropicChatOptions.Builder builder = AnthropicChatOptions.builder();
    
    if (request.getModel() != null) {
        builder.withModel(request.getModel());
    }
    
    if (request.getTemperature() != null) {
        builder.withTemperature(request.getTemperature().floatValue());
    }
    
    if (request.getMaxTokens() != null) {
        builder.withMaxTokens(request.getMaxTokens());
    }
    
    // Anthropic特有参数
    if (request.getTopP() != null) {
        builder.withTopP(request.getTopP().floatValue());
    }
    
    return builder.build();
}
```

## 完整使用示例

### 示例1：智能客服场景

```java
@Service
public class CustomerServiceBot {
    
    @Autowired
    private LightAIClient aiClient;
    
    public String handleCustomerQuery(String query, String userId, String userLevel) {
        // 根据用户等级动态调整参数
        EngineChatRequest.EngineChatRequestBuilder requestBuilder = EngineChatRequest.builder()
            .messages(List.of(new ChatMessage("user", query)))
            .user(userId);
        
        // VIP用户使用更好的模型和更多Token
        if ("VIP".equals(userLevel)) {
            requestBuilder
                .model("gpt-4-turbo")
                .maxTokens(3000)
                .temperature(0.7);
        } else {
            requestBuilder
                .model("gpt-3.5-turbo")
                .maxTokens(1000)
                .temperature(0.5);
        }
        
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(new ChatMessage("user", query)))
            .extraParams(Map.of(
                "temperature", requestBuilder.build().getTemperature(),
                "maxTokens", requestBuilder.build().getMaxTokens()
            ))
            .build();
        
        return aiClient.chat(request).block().getContent();
    }
}
```

### 示例2：内容生成服务

```java
@Service
public class ContentGenerator {
    
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    public String generateContent(String topic, ContentType type) {
        AIEngine engine = engineRegistry.get("openai-gpt4")
            .orElseThrow(() -> new RuntimeException("Engine not found"));
        
        // 根据内容类型调整参数
        EngineChatRequest request;
        
        switch (type) {
            case CREATIVE:
                // 创意内容：高温度，更多Token
                request = EngineChatRequest.builder()
                    .messages(List.of(new ChatMessage("user", "创作关于" + topic + "的内容")))
                    .model("gpt-4")
                    .temperature(1.2)
                    .maxTokens(4000)
                    .build();
                break;
                
            case TECHNICAL:
                // 技术文档：低温度，准确性优先
                request = EngineChatRequest.builder()
                    .messages(List.of(new ChatMessage("user", "写一篇关于" + topic + "的技术文档")))
                    .model("gpt-4-turbo")
                    .temperature(0.3)
                    .maxTokens(3000)
                    .build();
                break;
                
            case SUMMARY:
                // 摘要：低温度，少Token
                request = EngineChatRequest.builder()
                    .messages(List.of(new ChatMessage("user", "总结" + topic)))
                    .model("gpt-3.5-turbo")
                    .temperature(0.2)
                    .maxTokens(500)
                    .build();
                break;
                
            default:
                request = EngineChatRequest.builder()
                    .messages(List.of(new ChatMessage("user", topic)))
                    .build();
        }
        
        return engine.chat(request).block().getContent();
    }
    
    enum ContentType {
        CREATIVE, TECHNICAL, SUMMARY
    }
}
```

## 最佳实践

### 1. 参数验证

```java
private void validateParameters(EngineChatRequest request) {
    if (request.getTemperature() != null) {
        if (request.getTemperature() < 0.0 || request.getTemperature() > 2.0) {
            throw new IllegalArgumentException("Temperature must be between 0.0 and 2.0");
        }
    }
    
    if (request.getMaxTokens() != null) {
        if (request.getMaxTokens() < 1 || request.getMaxTokens() > 32000) {
            throw new IllegalArgumentException("MaxTokens must be between 1 and 32000");
        }
    }
}
```

### 2. 参数日志记录

```java
@Override
public Mono<ChatMessage> chat(EngineChatRequest request) {
    log.info("Chat request - Model: {}, Temperature: {}, MaxTokens: {}", 
             request.getModel(), 
             request.getTemperature(), 
             request.getMaxTokens());
    
    // ... 处理逻辑
}
```

### 3. 默认值管理

```java
public class ChatRequestDefaults {
    public static final Double DEFAULT_TEMPERATURE = 0.7;
    public static final Integer DEFAULT_MAX_TOKENS = 2000;
    public static final Double DEFAULT_TOP_P = 1.0;
    
    public static EngineChatRequest applyDefaults(EngineChatRequest request) {
        EngineChatRequest.EngineChatRequestBuilder builder = request.toBuilder();
        
        if (request.getTemperature() == null) {
            builder.temperature(DEFAULT_TEMPERATURE);
        }
        
        if (request.getMaxTokens() == null) {
            builder.maxTokens(DEFAULT_MAX_TOKENS);
        }
        
        return builder.build();
    }
}
```

## 总结

通过 `ChatOptionsBuilder` 和运行时参数覆盖机制，我们实现了：

1. ✅ **多提供商支持** - OpenAI、智谱AI、Claude等
2. ✅ **运行时覆盖** - 无需重启即可调整参数
3. ✅ **灵活配置** - 支持模型切换、参数调整
4. ✅ **易于扩展** - 添加新提供商只需实现一个方法
5. ✅ **类型安全** - 根据ChatModel类型自动选择正确的Options

这个设计使得Light AI Starter能够灵活应对各种场景需求，同时保持代码的清晰和可维护性。
