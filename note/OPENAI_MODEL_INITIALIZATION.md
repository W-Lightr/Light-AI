# OpenAI 模型初始化指南

## 问题背景

在`AIEngineFactory`中，我们需要正确初始化Spring AI的`OpenAiChatModel`。由于Spring AI的版本演进，初始化方式已经改变。

## 正确的初始化方式

### 1. OpenAiApi 初始化

```java
// 使用Builder模式创建OpenAiApi
OpenAiApi.Builder apiBuilder = OpenAiApi.builder();

// 必需：设置API Key
apiBuilder.apiKey(new SimpleApiKey(config.getApiKey()));

// 可选：设置自定义Base URL（用于DeepSeek、月之暗面等兼容OpenAI的服务）
if (config.getBaseUrl() != null && !config.getBaseUrl().isEmpty()) {
    apiBuilder.baseUrl(config.getBaseUrl());
}

OpenAiApi api = apiBuilder.build();
```

### 2. OpenAiChatOptions 配置

```java
OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
    .withModel(config.getModel())              // 必需：模型名称
    .withTemperature(0.7)                      // 可选：温度参数
    .withMaxTokens(2000)                       // 可选：最大Token数
    .withTopP(1.0)                             // 可选：Top-P采样
    .withFrequencyPenalty(0.0)                 // 可选：频率惩罚
    .withPresencePenalty(0.0);                 // 可选：存在惩罚

OpenAiChatOptions options = optionsBuilder.build();
```

### 3. OpenAiChatModel 创建

```java
// 使用Builder模式创建OpenAiChatModel
OpenAiChatModel chatModel = OpenAiChatModel.builder()
    .openAiApi(api)                            // 设置API实例
    .defaultOptions(options)                   // 设置默认选项
    .build();
```

## 完整实现

```java
private ChatModel createOpenAiCompatibleModel(ProviderConfig config) {
    // 1. 创建OpenAiApi实例
    OpenAiApi.Builder apiBuilder = OpenAiApi.builder();
    
    // 设置API Key（必需）
    if (config.getApiKey() != null && !config.getApiKey().isEmpty()) {
        apiBuilder.apiKey(new SimpleApiKey(config.getApiKey()));
    } else {
        throw new IllegalArgumentException("API Key is required for provider: " + config.getId());
    }
    
    // 设置Base URL（如果提供）
    if (config.getBaseUrl() != null && !config.getBaseUrl().isEmpty()) {
        apiBuilder.baseUrl(config.getBaseUrl());
    }
    
    OpenAiApi api = apiBuilder.build();

    // 2. 配置Chat Options
    OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
        .withModel(config.getModel());
    
    // 从extra配置中获取可选参数
    if (config.getExtra() != null) {
        // Temperature
        if (config.getExtra().containsKey("temperature")) {
            Object temp = config.getExtra().get("temperature");
            optionsBuilder.withTemperature(temp instanceof Number ? ((Number) temp).doubleValue() : 0.7);
        } else {
            optionsBuilder.withTemperature(0.7);
        }
        
        // MaxTokens
        if (config.getExtra().containsKey("maxTokens")) {
            Object maxTokens = config.getExtra().get("maxTokens");
            optionsBuilder.withMaxTokens(maxTokens instanceof Number ? ((Number) maxTokens).intValue() : 2000);
        } else {
            optionsBuilder.withMaxTokens(2000);
        }
        
        // 其他可选参数
        if (config.getExtra().containsKey("topP")) {
            Object topP = config.getExtra().get("topP");
            optionsBuilder.withTopP(topP instanceof Number ? ((Number) topP).doubleValue() : null);
        }
        
        if (config.getExtra().containsKey("frequencyPenalty")) {
            Object penalty = config.getExtra().get("frequencyPenalty");
            optionsBuilder.withFrequencyPenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
        }
        
        if (config.getExtra().containsKey("presencePenalty")) {
            Object penalty = config.getExtra().get("presencePenalty");
            optionsBuilder.withPresencePenalty(penalty instanceof Number ? ((Number) penalty).doubleValue() : null);
        }
    } else {
        // 默认值
        optionsBuilder.withTemperature(0.7);
        optionsBuilder.withMaxTokens(2000);
    }
    
    OpenAiChatOptions options = optionsBuilder.build();

    // 3. 使用Builder模式创建OpenAiChatModel
    return OpenAiChatModel.builder()
        .openAiApi(api)
        .defaultOptions(options)
        .build();
}
```

## 配置示例

### OpenAI 官方

```json
{
  "id": "openai-gpt4",
  "type": "openai",
  "model": "gpt-4",
  "apiKey": "${OPENAI_API_KEY}",
  "extra": {
    "engineType": "spring-ai",
    "temperature": 0.7,
    "maxTokens": 2000
  }
}
```

**说明**：使用OpenAI官方API时，不需要设置`baseUrl`，会自动使用`https://api.openai.com`。

### DeepSeek（兼容OpenAI）

```json
{
  "id": "deepseek",
  "type": "openai",
  "model": "deepseek-chat",
  "baseUrl": "https://api.deepseek.com",
  "apiKey": "${DEEPSEEK_API_KEY}",
  "extra": {
    "engineType": "spring-ai",
    "temperature": 0.7,
    "maxTokens": 4000
  }
}
```

### 月之暗面（兼容OpenAI）

```json
{
  "id": "moonshot",
  "type": "openai",
  "model": "moonshot-v1-8k",
  "baseUrl": "https://api.moonshot.cn",
  "apiKey": "${MOONSHOT_API_KEY}",
  "extra": {
    "engineType": "spring-ai",
    "temperature": 0.3,
    "maxTokens": 8000
  }
}
```

### 智谱AI（兼容OpenAI）

```json
{
  "id": "zhipu",
  "type": "openai",
  "model": "glm-4",
  "baseUrl": "https://open.bigmodel.cn/api/paas/v4",
  "apiKey": "${ZHIPU_API_KEY}",
  "extra": {
    "engineType": "spring-ai",
    "temperature": 0.95,
    "maxTokens": 2000,
    "topP": 0.7
  }
}
```

## 支持的参数

### 必需参数

| 参数 | 类型 | 说明 | 示例 |
|------|------|------|------|
| `model` | String | 模型名称 | `gpt-4`, `deepseek-chat` |
| `apiKey` | String | API密钥 | `sk-xxx` |

### 可选参数（在extra中配置）

| 参数 | 类型 | 默认值 | 范围 | 说明 |
|------|------|--------|------|------|
| `temperature` | Double | 0.7 | 0.0-2.0 | 控制随机性，越高越随机 |
| `maxTokens` | Integer | 2000 | 1-∞ | 最大生成Token数 |
| `topP` | Double | null | 0.0-1.0 | 核采样参数 |
| `frequencyPenalty` | Double | null | -2.0-2.0 | 频率惩罚，降低重复内容 |
| `presencePenalty` | Double | null | -2.0-2.0 | 存在惩罚，鼓励新话题 |

## 关键点

### 1. API Key 验证

```java
if (config.getApiKey() == null || config.getApiKey().isEmpty()) {
    throw new IllegalArgumentException("API Key is required for provider: " + config.getId());
}
```

必须验证API Key的存在，否则会在运行时报错。

### 2. SimpleApiKey vs NoopApiKey

```java
// 正确：使用SimpleApiKey
apiBuilder.apiKey(new SimpleApiKey(config.getApiKey()));

// 错误：NoopApiKey会导致认证失败
apiBuilder.apiKey(new NoopApiKey());
```

### 3. 类型安全的参数读取

```java
// 正确：检查类型并转换
Object temp = config.getExtra().get("temperature");
double temperature = temp instanceof Number ? ((Number) temp).doubleValue() : 0.7;

// 错误：直接类型转换可能抛出ClassCastException
double temperature = (Double) config.getExtra().get("temperature");
```

从JSON解析的数字可能是`Integer`、`Long`、`Double`等类型，需要安全转换。

### 4. Builder 模式（推荐）

```java
// Spring AI 1.0+ 推荐使用Builder模式
OpenAiChatModel chatModel = OpenAiChatModel.builder()
    .openAiApi(api)
    .defaultOptions(options)
    .build();

// 旧版本的构造函数方式（不推荐）
// OpenAiChatModel chatModel = new OpenAiChatModel(api, options);
```

## 错误处理

### 1. API Key缺失

```java
try {
    createOpenAiCompatibleModel(config);
} catch (IllegalArgumentException e) {
    log.error("Provider配置错误: {}", e.getMessage());
    throw e;
}
```

### 2. Base URL无效

```java
try {
    OpenAiApi api = apiBuilder.build();
} catch (Exception e) {
    log.error("无效的Base URL: {}", config.getBaseUrl());
    throw new RuntimeException("Failed to create OpenAI API", e);
}
```

### 3. 参数类型错误

```java
try {
    double temperature = ((Number) config.getExtra().get("temperature")).doubleValue();
} catch (ClassCastException e) {
    log.warn("temperature参数类型错误，使用默认值0.7");
    temperature = 0.7;
}
```

## 测试

### 单元测试示例

```java
@Test
void testCreateOpenAiModel() {
    ProviderConfig config = new ProviderConfig();
    config.setId("test-openai");
    config.setType("openai");
    config.setModel("gpt-4");
    config.setApiKey("sk-test-key");
    
    Map<String, Object> extra = new HashMap<>();
    extra.put("temperature", 0.8);
    extra.put("maxTokens", 3000);
    config.setExtra(extra);
    
    AIEngine engine = engineFactory.createEngine(config);
    
    assertNotNull(engine);
    assertTrue(engine instanceof SpringAIEngine);
}
```

### 集成测试示例

```java
@Test
void testChatWithRealModel() {
    ProviderConfig config = new ProviderConfig();
    config.setId("openai-test");
    config.setType("openai");
    config.setModel("gpt-4");
    config.setApiKey(System.getenv("OPENAI_API_KEY"));
    
    AIEngine engine = engineFactory.createEngine(config);
    engine.initialize();
    
    EngineChatRequest request = EngineChatRequest.builder()
        .messages(List.of(new ChatMessage("user", "Hello!")))
        .build();
    
    Mono<ChatMessage> response = engine.chat(request);
    
    assertNotNull(response.block());
}
```

## 总结

正确的OpenAI模型初始化需要：

1. ✅ 使用`OpenAiApi.Builder`创建API实例
2. ✅ 使用`SimpleApiKey`设置API密钥
3. ✅ 可选的自定义Base URL支持
4. ✅ 使用`OpenAiChatOptions.Builder`配置参数
5. ✅ 使用`OpenAiChatModel.builder()`创建模型
6. ✅ 类型安全的参数读取
7. ✅ 完善的错误处理

这个实现支持：
- OpenAI官方API
- 所有兼容OpenAI API的服务（DeepSeek、月之暗面、智谱等）
- 灵活的参数配置
- 运行时动态刷新
