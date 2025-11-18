# 架构重构总结

## 重构目标

将项目从**强依赖Spring AI**的架构重构为**LightAIClient统一入口 + AIEngine抽象层**的灵活架构。

## 核心问题

### 旧架构的问题
```java
// ❌ 旧代码：直接依赖Spring AI
@Component
public class ProviderFactory {
    public ChatClient createChatClient(ProviderConfig config) {
        ChatModel chatModel = createChatModel(...);  // Spring AI的类
        return ChatClient.builder(chatModel).build(); // Spring AI的类
    }
}

@Component
public class LightAIClient {
    public Mono<ChatMessage> chat(ChatRequest request) {
        ChatClient client = registry.getChatClient(...);  // Spring AI的类
        return client.prompt(...).call();  // Spring AI的API
    }
}
```

**问题点**：
- 代码中到处都是Spring AI的类（`ChatClient`、`ChatModel`）
- 无法使用其他AI服务（OpenAI官方SDK、自定义HTTP等）
- 扩展困难，必须通过Spring AI

## 重构后的架构

### 架构图

```
┌─────────────────────────────────────────────┐
│         应用层 (User Application)            │
│                                              │
│  @Autowired                                 │
│  private LightAIClient client; ← 统一入口   │
│                                              │
│  client.chat(request);                      │
└─────────────────────────────────────────────┘
                    ↓
┌─────────────────────────────────────────────┐
│        LightAIClient (统一客户端)            │
│  • chat(request) - 普通聊天                 │
│  • chatStream(request) - 流式聊天           │
│  • chatWithConversation() - 对话管理        │
│  • 协调各组件工作                           │
└─────────────────────────────────────────────┘
         ↓                    ↓
┌─────────────────┐  ┌──────────────────┐
│ProviderRegistry │  │AIEngineRegistry  │
│(配置管理)       │  │(引擎实例管理)    │
└─────────────────┘  └──────────────────┘
                           ↓
┌─────────────────────────────────────────────┐
│        AIEngine (抽象引擎接口)               │
│  • chat(request) - 统一聊天接口             │
│  • chatStream(request) - 统一流式接口       │
│  • 完全框架无关                             │
└─────────────────────────────────────────────┘
                    ↓
    ┌───────────────┴───────────────┬──────────┐
    ↓                               ↓          ↓
┌──────────┐  ┌──────────────┐  ┌──────────┐
│SpringAI  │  │CustomEngine  │  │OpenAI    │
│Engine    │  │(HTTP直调)    │  │SDK Engine│
└──────────┘  └──────────────┘  └──────────┘
```

### 关键改进

#### 1. LightAIClient - 统一入口

**新实现**：
```java
@Component
public class LightAIClient {
    
    private final ProviderRegistry providerRegistry;      // 配置管理
    private final AIEngineRegistry engineRegistry;        // 引擎管理
    private final MiddlewareManager middlewareManager;    // 中间件
    
    public Mono<ChatMessage> chat(ChatRequest request) {
        // ✅ 使用抽象的AIEngine接口
        AIEngine engine = engineRegistry.get(request.getProviderId())
            .orElseThrow();
        
        // ✅ 框架无关的请求格式
        EngineChatRequest engineRequest = convertToEngineRequest(request);
        
        // ✅ 调用统一接口
        return middlewareManager.execute(context, ctx -> {
            return engine.chat(engineRequest);
        });
    }
}
```

**优势**：
- 对外提供统一的、框架无关的API
- 用户只需注入`LightAIClient`一个类
- API保持一致，底层可以任意切换

#### 2. AIEngine - 抽象接口

**接口定义**：
```java
public interface AIEngine {
    // 引擎标识
    String getName();
    String getType();
    
    // 核心能力（框架无关）
    Mono<ChatMessage> chat(EngineChatRequest request);
    Flux<String> chatStream(EngineChatRequest request);
    
    // 生命周期
    void initialize();
    void shutdown();
    boolean isAvailable();
}
```

**实现示例 - SpringAIEngine**：
```java
public class SpringAIEngine implements AIEngine {
    
    private final ChatModel chatModel;      // Spring AI的类
    private final ChatClient chatClient;    // Spring AI的类
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 转换为Spring AI格式
        Prompt prompt = convertToSpringAIPrompt(request);
        
        // 调用Spring AI
        ChatResponse response = chatClient.prompt(prompt).call().chatResponse();
        
        // 转换回统一格式
        return Mono.just(convertToChatMessage(response));
    }
    
    // 所有Spring AI相关代码都隔离在这里
}
```

**实现示例 - CustomEngine**：
```java
public class CustomAIEngine implements AIEngine {
    
    private final String apiKey;
    private final String baseUrl;
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // ✅ 直接HTTP调用，不依赖任何框架
        return webClient.post()
            .uri(baseUrl + "/chat")
            .header("Authorization", "Bearer " + apiKey)
            .bodyValue(buildRequestBody(request))
            .retrieve()
            .bodyToMono(ChatMessage.class);
    }
}
```

#### 3. ProviderFactory - 引擎工厂

**新实现**：
```java
@Component
public class ProviderFactory {
    
    private final AIEngineFactory engineFactory;
    private final AIEngineRegistry engineRegistry;
    private final ProviderRegistry providerRegistry;
    
    /**
     * 初始化Provider
     * ✅ 不再创建ChatClient
     * ✅ 创建AIEngine并注册
     */
    public void initializeProvider(ProviderConfig config) {
        // 1. 创建AI引擎
        AIEngine engine = engineFactory.createEngine(config);
        
        // 2. 初始化引擎
        engine.initialize();
        
        // 3. 注册引擎
        engineRegistry.register(config.getId(), engine);
        
        // 4. 注册配置
        providerRegistry.register(config.getId(), config);
    }
}
```

**对比**：
```java
// ❌ 旧实现
public ChatClient createChatClient(ProviderConfig config) {
    ChatModel chatModel = createChatModel(...);
    return ChatClient.builder(chatModel).build();
}

// ✅ 新实现
public void initializeProvider(ProviderConfig config) {
    AIEngine engine = engineFactory.createEngine(config);
    engineRegistry.register(config.getId(), engine);
}
```

#### 4. ProviderRegistry - 配置注册表

**新实现**：
```java
@Component
public class ProviderRegistry {
    
    // ✅ 只存储配置
    private final Map<String, ProviderConfig> providers;
    private final Map<String, String> aliases;
    
    // ❌ 移除了 ChatClient 缓存
    // private final Map<String, ChatClient> chatClients;
    
    /**
     * ✅ 只注册配置，不创建实例
     */
    public void register(String providerId, ProviderConfig config) {
        providers.put(providerId, config);
        // 注册别名...
    }
    
    /**
     * ✅ 只返回配置
     */
    public Optional<ProviderConfig> get(String providerId) {
        return Optional.ofNullable(providers.get(providerId));
    }
}
```

**职责分离**：
- `ProviderRegistry`: 管理配置
- `AIEngineRegistry`: 管理引擎实例

#### 5. AIEngineRegistry - 引擎注册表

**实现**：
```java
@Component
public class AIEngineRegistry {
    
    private final Map<String, AIEngine> engines = new ConcurrentHashMap<>();
    
    public void register(String id, AIEngine engine) {
        engine.initialize();
        engines.put(id, engine);
    }
    
    public Optional<AIEngine> get(String id) {
        return Optional.ofNullable(engines.get(id));
    }
    
    public void remove(String id) {
        AIEngine engine = engines.remove(id);
        if (engine != null) {
            engine.shutdown();
        }
    }
}
```

#### 6. AIEngineFactory - 引擎工厂

**实现**：
```java
@Component
public class AIEngineFactory {
    
    public AIEngine createEngine(ProviderConfig config) {
        String engineType = determineEngineType(config);
        
        switch (engineType) {
            case "spring-ai":
                return createSpringAIEngine(config);
            case "custom":
                return createCustomEngine(config);
            case "openai-sdk":
                return createOpenAISDKEngine(config);
            default:
                throw new IllegalArgumentException("Unknown engine type");
        }
    }
}
```

## 使用示例

### 用户代码（完全不变！）

```java
@Service
public class MyService {
    
    @Autowired
    private LightAIClient client;  // 统一入口
    
    public void chat() {
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(ChatMessage.user("你好")))
            .build();
        
        // API完全一致
        ChatMessage response = client.chat(request).block();
        System.out.println(response.getContent());
    }
}
```

### 配置示例

```yaml
lightr:
  ai:
    providers:
      # 使用Spring AI引擎
      - id: openai-gpt4
        type: openai
        model: gpt-4
        apiKey: ${OPENAI_API_KEY}
        extra:
          engineType: spring-ai  # 指定引擎类型
          
      # 使用自定义引擎
      - id: custom-llm
        type: custom
        model: custom-model
        baseUrl: https://api.custom.com
        apiKey: ${CUSTOM_API_KEY}
        extra:
          engineType: custom
```

### 切换引擎（无需修改代码）

```java
// 使用Spring AI引擎
ChatRequest req1 = ChatRequest.builder()
    .providerId("openai-gpt4")  // 配置为spring-ai
    .messages(...)
    .build();
client.chat(req1).block();

// 使用自定义引擎
ChatRequest req2 = ChatRequest.builder()
    .providerId("custom-llm")  // 配置为custom
    .messages(...)
    .build();
client.chat(req2).block();

// API完全一致！
```

## 重构收益

### 1. 架构更清晰

| 组件 | 职责 | 依赖 |
|------|------|------|
| LightAIClient | 统一入口，协调组件 | AIEngine接口 |
| AIEngine | 引擎抽象接口 | 无框架依赖 |
| SpringAIEngine | Spring AI适配器 | Spring AI（隔离） |
| AIEngineRegistry | 引擎实例管理 | AIEngine接口 |
| ProviderRegistry | 配置管理 | 无 |
| ProviderFactory | 初始化协调 | 上述所有 |

### 2. 解耦彻底

**旧架构**：
```
用户代码 → ChatClient(Spring AI) → ChatModel(Spring AI)
         强依赖 ↑               强依赖 ↑
```

**新架构**：
```
用户代码 → LightAIClient → AIEngine接口 → 多种实现
         依赖抽象 ↑        依赖抽象 ↑     可插拔 ↑
```

### 3. 扩展容易

添加新引擎只需：

1. 实现`AIEngine`接口
2. 在`AIEngineFactory`中添加创建逻辑
3. 在配置中指定`engineType`

**无需修改任何用户代码！**

### 4. 测试友好

```java
// 可以Mock AIEngine进行测试
@Test
void testChat() {
    AIEngine mockEngine = mock(AIEngine.class);
    when(mockEngine.chat(any())).thenReturn(Mono.just(mockMessage));
    
    engineRegistry.register("test", mockEngine);
    
    ChatMessage result = client.chat(request).block();
    assertThat(result).isNotNull();
}
```

## 文件变更清单

### 新增文件

1. `AIEngine.java` - 引擎抽象接口
2. `EngineChatRequest.java` - 统一请求格式
3. `SpringAIEngine.java` - Spring AI引擎实现
4. `CustomAIEngine.java` - 自定义引擎示例
5. `AIEngineRegistry.java` - 引擎注册表
6. `AIEngineFactory.java` - 引擎工厂

### 修改文件

1. `LightAIClient.java` - 使用AIEngine替代ChatClient
2. `ProviderFactory.java` - 创建AIEngine而非ChatClient
3. `ProviderRegistry.java` - 只管理配置，不管理实例

### 文档文件

1. `ARCHITECTURE_OVERVIEW.md` - 架构概览
2. `POM_EXPLANATION.md` - POM详解
3. `MIGRATION_GUIDE.md` - 迁移指南
4. `REFACTORING_SUMMARY.md` - 重构总结（本文档）

## 
