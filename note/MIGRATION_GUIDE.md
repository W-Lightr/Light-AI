# 架构迁移指南

## 概述

本指南说明如何从旧的Spring AI耦合架构迁移到新的LightAIClient统一入口架构。

## 架构对比

### 旧架构（Spring AI耦合）

```
用户代码
    ↓ 直接依赖
ChatClient (Spring AI的类)
    ↓
ChatModel (Spring AI的类)
    ↓
OpenAI API
```

**问题**：
- 强依赖Spring AI框架
- 无法使用其他AI服务
- 代码耦合严重
- 扩展困难

### 新架构（LightAIClient统一入口）

```
用户代码
    ↓ 统一入口
LightAIClient (框架无关)
    ↓ 抽象接口
AIEngine (抽象层)
    ↓ 多种实现
┌──────────┬──────────┬──────────┐
│Spring AI │ 自定义   │ OpenAI   │
│ Engine   │ Engine   │ SDK等    │
└──────────┴──────────┴──────────┘
```

**优势**：
- 框架无关的统一API
- 支持任意AI引擎
- 易于扩展
- 高度解耦

## 核心类变更

### 1. LightAIClient (修改)

**旧实现** (依赖Spring AI):
```java
@Component
public class LightAIClient {
    
    private final ProviderRegistry providerRegistry;
    
    public Mono<ChatMessage> chat(ChatRequest request) {
        // ❌ 直接使用Spring AI的ChatClient
        ChatClient chatClient = providerRegistry.getChatClient(
            request.getProviderId()
        );
        
        // ❌ 调用Spring AI的API
        ChatResponse response = chatClient
            .prompt(new Prompt(messages))
            .call()
            .chatResponse();
            
        return Mono.just(convertToChatMessage(response));
    }
}
```

**新实现** (使用AIEngine):
```java
@Component
public class LightAIClient {
    
    private final ProviderRegistry providerRegistry;
    private final AIEngineRegistry engineRegistry;  // ✅ 新增
    private final MiddlewareManager middlewareManager;
    
    public Mono<ChatMessage> chat(ChatRequest request) {
        return Mono.defer(() -> {
            // ✅ 使用AIEngine抽象接口
            AIEngine engine = engineRegistry.get(request.getProviderId())
                .orElseThrow(() -> new IllegalStateException("Engine not available"));
            
            // ✅ 构建框架无关的请求
            EngineChatRequest engineRequest = convertToEngineRequest(request);
            
            // ✅ 执行中间件链
            return middlewareManager.execute(context, ctx -> {
                // ✅ 调用统一接口
                return engine.chat(engineRequest);
            });
        });
    }
}
```

**变更要点**：
- 不再直接依赖`ChatClient`
- 使用`AIEngineRegistry`获取引擎
- 使用`EngineChatRequest`统一请求格式
- 集成中间件机制

### 2. ProviderRegistry (修改)

**旧实现**:
```java
@Component
public class ProviderRegistry {
    
    // ❌ 缓存Spring AI的ChatClient
    private final Map<String, ChatClient> chatClients = new ConcurrentHashMap<>();
    
    public Optional<ChatClient> getChatClient(String providerId) {
        return Optional.ofNullable(chatClients.get(providerId));
    }
    
    public void registerChatClient(String providerId, ChatClient chatClient) {
        chatClients.put(providerId, chatClient);
    }
}
```

**新实现**:
```java
@Component
public class ProviderRegistry {
    
    // ✅ 只管理配置，不管理实例
    private final Map<String, ProviderConfig> providers = new ConcurrentHashMap<>();
    
    public Optional<ProviderConfig> get(String providerId) {
        return Optional.ofNullable(providers.get(providerId));
    }
    
    public void register(String providerId, ProviderConfig config) {
        providers.put(providerId, config);
    }
}
```

**变更要点**：
- 不再存储`ChatClient`实例
- 只存储`ProviderConfig`配置
- 实例管理移到`AIEngineRegistry`

### 3. ProviderFactory (修改)

**旧实现**:
```java
@Component
public class ProviderFactory {
    
    // ❌ 返回Spring AI的ChatClient
    public ChatClient createChatClient(ProviderConfig config) {
        String springAiProvider = resolveProviderId(config);
        
        // ❌ 创建Spring AI的ChatModel
        ChatModel chatModel = createChatModel(springAiProvider, config);
        
        // ❌ 返回Spring AI的ChatClient
        return ChatClient.builder(chatModel)
            .defaultSystem(config.getSystemPrompt())
            .build();
    }
}
```

**新实现**:
```java
@Component
public class ProviderFactory {
    
    private final AIEngineFactory engineFactory;  // ✅ 新增
    
    // ✅ 使用AIEngineFactory创建引擎
    public void initializeProvider(ProviderConfig config) {
        // ✅ 创建AI引擎
        AIEngine engine = engineFactory.createEngine(config);
        
        // ✅ 注册到AIEngineRegistry
        engineRegistry.register(config.getId(), engine);
        
        // ✅ 注册配置到ProviderRegistry
        providerRegistry.register(config.getId(), config);
    }
}
```

**变更要点**：
- 不再创建`ChatClient`
- 使用`AIEngineFactory`创建引擎
- 分离配置管理和实例管理

## 新增核心类

### 1. AIEngine (新增接口)

```java
/**
 * AI引擎统一接口
 * 所有AI引擎必须实现此接口
 */
public interface AIEngine {
    
    // 引擎标识
    String getName();
    String getType();
    
    // 核心能力
    Mono<ChatMessage> chat(EngineChatRequest request);
    Flux<String> chatStream(EngineChatRequest request);
    
    // 生命周期
    void initialize();
    void shutdown();
    boolean isAvailable();
}
```

**作用**：
- 定义所有AI引擎的统一接口
- 完全框架无关
- 支持多种实现

### 2. SpringAIEngine (新增实现)

```java
/**
 * Spring AI引擎实现
 * 将Spring AI封装为AIEngine
 */
public class SpringAIEngine implements AIEngine {
    
    private final ChatModel chatModel;  // Spring AI的类
    private final ChatClient chatClient;  // Spring AI的类
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 转换为Spring AI格式
        List<Message> messages = convertToSpringAIMessages(request);
        Prompt prompt = new Prompt(messages);
        
        // 调用Spring AI
        ChatResponse response = chatClient.prompt(prompt).call().chatResponse();
        
        // 转换回统一格式
        return Mono.just(convertToChatMessage(response));
    }
    
    // 实现其他接口方法...
}
```

**作用**：
- 将Spring AI适配到AIEngine接口
- 隔离所有Spring AI相关代码
- 用户代码不再直接接触Spring AI

### 3. AIEngineRegistry (新增)

```java
/**
 * AI引擎注册表
 * 管理所有引擎实例
 */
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
    
    public List<String> getAllEngineIds() {
        return new ArrayList<>(engines.keySet());
    }
}
```

**作用**：
- 集中管理所有引擎实例
- 提供统一的引擎访问接口
- 管理引擎生命周期

### 4. AIEngineFactory (新增)

```java
/**
 * AI引擎工厂
 * 根据配置创建对应的引擎
 */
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
                throw new IllegalArgumentException("Unknown engine type: " + engineType);
        }
    }
    
    private AIEngine createSpringAIEngine(ProviderConfig config) {
        // 创建Spring AI引擎
        ChatModel chatModel = ...; // 从Spring AI创建
        return new SpringAIEngine(chatModel);
    }
    
    private AIEngine createCustomEngine(ProviderConfig config) {
        // 创建自定义引擎
        return new CustomAIEngine(config);
    }
}
```

**作用**：
- 根据配置创建不同类型的引擎
- 封装引擎创建逻辑
- 支持动态扩展新引擎类型

### 5. EngineChatRequest (新增)

```java
/**
 * 统一的引擎请求格式
 * 框架无关
 */
@Data
@Builder
public class EngineChatRequest {
    private List<ChatMessage> messages;
    private String systemPrompt;
    private String model;
    private Double temperature;
    private Integer maxTokens;
    private List<ToolDefinition> tools;
    private Map<String, Object> extraParams;
    private boolean stream;
}
```

**作用**：
- 提供框架无关的请求格式
- 支持所有AI引擎
- 易于扩展新参数

## 迁移步骤

### 步骤1: 保持向后兼容

在迁移过程中，暂时保留旧的实现，确保现有功能不受影响。

```java
@Component
public class LightAIClient {
    
    private final ProviderRegistry providerRegistry;
    private final AIEngineRegistry engineRegistry;
    
    public Mono<ChatMessage> chat(ChatRequest request) {
        // 尝试使用新的AIEngine
        Optional<AIEngine> engine = engineRegistry.get(request.getProviderId());
        if (engine.isPresent()) {
            return chatWithEngine(engine.get(), request);
        }
        
        // 回退到旧的ChatClient
        return chatWithChatClient(request);
    }
}
```

### 步骤2: 实现Spring AI引擎

创建`SpringAIEngine`，将现有的Spring AI逻辑封装：

```java
public class SpringAIEngine implements AIEngine {
    // 将ProviderFactory中的Spring AI代码迁移到这里
}
```

### 步骤3: 更新配置支持

添加引擎类型配置：

```yaml
lightr:
  ai:
    providers:
      - id: openai-gpt4
        type: openai
        model: gpt-4
        extra:
          engineType: spring-ai  # 新增配置项
```

### 步骤4: 更新自动配置

修改`LightrAiAutoConfiguration`，注册新的组件：

```java
@Configuration
@AutoConfiguration
public class LightrAiAutoConfiguration {
    
    @Bean
    @ConditionalOnMissingBean
    public AIEngineRegistry aiEngineRegistry() {
        return new AIEngineRegistry();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public AIEngineFactory aiEngineFactory() {
        return new AIEngineFactory();
    }
    
    // ... 其他Bean配置
}
```

### 步骤5: 迁移初始化逻辑

更新Provider初始化：

```java
@Component
public class ProviderInitializer implements ApplicationRunner {
    
    @Override
    public void run(ApplicationArguments args) {
        properties.getProviders().forEach(config -> {
            // 新逻辑：创建AIEngine
            AIEngine engine = engineFactory.createEngine(config);
            engineRegistry.register(config.getId(), engine);
            
            // 注册配置
            providerRegistry.register(config.getId(), config);
        });
    }
}
```

### 步骤6: 移除旧代码

确认新架构工作正常后，逐步移除旧的实现：

1. 移除`ProviderRegistry`中的`ChatClient`缓存
2. 移除`ProviderFactory`中直接创建`ChatClient`的代码
3. 移除`LightAIClient`中的`ChatClient`依赖

## 配置迁移

### 旧配置 (保持不变)

```yaml
lightr:
  ai:
    providers:
      - id: openai-gpt4
        type: openai
        model: gpt-4
        apiKey: ${OPENAI_API_KEY}
```

### 新配置 (可选，向后兼容)

```yaml
lightr:
  ai:
    providers:
      - id: openai-gpt4
        type: openai
        model: gpt-4
        apiKey: ${OPENAI_API_KEY}
        extra:
          engineType: spring-ai  # 显式指定引擎类型（可选）
```

**说明**：
- 如果不指定`engineType`，默认使用Spring AI引擎
- 完全向后兼容旧配置

## 用户代码迁移

### 用户代码无需修改！

```java
@Service
public class MyService {
    
    @Autowired
    private LightAIClient client;  // 依然是LightAIClient
    
    public void chat() {
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(ChatMessage.user("你好")))
            .build();
        
        // API完全不变
        ChatMessage response = client.chat(request).block();
    }
}
```

**用户视角**：
- API完全一致
- 无需修改任何代码
- 透明升级

## 测试策略

### 1. 单元测试

测试新的AIEngine实现：

```java
@Test
void testSpringAIEngine() {
    SpringAIEngine engine = new SpringAIEngine(chatModel);
    
    EngineChatRequest request = EngineChatRequest.builder()
        .messages(List.of(ChatMessage.user("测试")))
        .build();
    
    Mono<ChatMessage> result = engine.chat(request);
    
    StepVerifier.create(result)
        .assertNext(msg -> assertThat(msg.getContent()).isNotNull())
        .verifyComplete();
}
```

### 2. 集成测试

测试完整流程：

```java
@SpringBootTest
class LightAIClientIntegrationTest {
    
    @Autowired
    private LightAIClient client;
    
    @Test
    void testChatWithSpringAIEngine() {
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(ChatMessage.user("你好")))
            .build();
        
        Mono<ChatMessage> result = client.chat(request);
        
        StepVerifier.create(result)
            .assertNext(msg -> {
                assertThat(msg.getContent()).isNotNull();
                assertThat(msg.getRole()).isEqualTo(MessageRole.ASSISTANT);
            })
            .verifyComplete();
    }
}
```

### 3. 向后兼容测试

确保旧配置仍然工作：

```java
@Test
void testBackwardCompatibility() {
    // 使用旧配置格式
    ProviderConfig oldFormatConfig = new ProviderConfig();
    oldFormatConfig.setId("test");
    oldFormatConfig.setType("openai");
    // 不设置engineType
    
    // 应该默认使用Spring AI引擎
    AIEngine engine = engineFactory.createEngine(oldFormatConfig);
    
    assertThat(engine).isInstanceOf(SpringAIEngine.class);
}
```

## 回滚方案

如果迁移过程中出现问题，可以通过配置快速回滚：

```yaml
lightr:
  ai:
    # 临时禁用新架构
    use-legacy-mode: true
```

然后在代码中：

```java
public Mono<ChatMessage> chat(ChatRequest request) {
    if (properties.isUseLegacyMode()) {
        return chatWithLegacyMode(request);
    }
    return chatWithNewArchitecture(request);
}
```

## 总结

### 迁移收益

1. **架构更清晰**: LightAIClient作为统一入口，职责明确
2. **扩展性更强**: 轻松添加新的AI引擎
3. **耦合度更低**: 不再强依赖Spring AI
4. **维护性更好**: 各组件职责单一，易于维护

### 迁移成本

1. **开发工作量**: 需要实现新的AIEngine层
2. **测试工作量**: 需要全面测试新架构
3. **风险可控**: 保持向后兼容，可以逐步迁移

### 推荐迁移策略

1. **阶段1**: 实现新架构，保持向后兼容
2. **阶段2**: 在测试环境充分测试
3. **阶段3**: 灰度发布，逐步切换
4. **阶段4**: 移除旧代码，完全切换到新架构

这样的迁移策略既能享受新架构的好处，又能最大程度降低风险。
