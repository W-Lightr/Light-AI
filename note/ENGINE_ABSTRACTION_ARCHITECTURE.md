
# AI引擎抽象层架构设计

## 问题背景

你提出了一个关键问题:
> "我发现很多地方都依赖了Spring AI的类,比如ChatModel,但Spring AI只是其中一个引擎,我未来会有自定义的引擎"

这是一个非常重要的架构设计问题!

## 核心问题

### ❌ 原有设计的问题

```java
// ProviderFactory.java - 直接依赖Spring AI
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.client.ChatClient;

public ChatClient createChatClient(ProviderConfig config) {
    ChatModel chatModel = createChatModel(...);  // Spring AI的类
    return ChatClient.builder(chatModel).build(); // Spring AI的类
}
```

**问题:**
1. 核心代码强依赖Spring AI的类
2. 无法支持自定义引擎
3. 切换或添加新引擎需要大量修改代码
4. 框架的灵活性受限

---

## ✅ 解决方案:引擎抽象层

### 架构设计

```
┌─────────────────────────────────────────────────────────┐
│                  LightAI Client (业务层)                  │
│           使用统一的 AIEngine 接口                         │
└─────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────┐
│              AIEngine 接口 (抽象层)                        │
│  - chat(EngineChatRequest)                              │
│  - chatStream(EngineChatRequest)                        │
│  - initialize() / shutdown()                            │
└─────────────────────────────────────────────────────────┘
                              │
                ┌─────────────┼─────────────┐
                ▼             ▼             ▼
       ┌────────────┐  ┌────────────┐  ┌────────────┐
       │ Spring AI  │  │  Custom    │  │  OpenAI    │
       │  Engine    │  │  Engine    │  │  SDK       │
       │  (适配器)   │  │  (自定义)   │  │  Engine    │
       └────────────┘  └────────────┘  └────────────┘
              │              │              │
              ▼              ▼              ▼
       ┌────────────┐  ┌────────────┐  ┌────────────┐
       │ Spring AI  │  │ HTTP API   │  │ Official   │
       │  Library   │  │ WebClient  │  │ OpenAI SDK │
       └────────────┘  └────────────┘  └────────────┘
```

---

## 核心组件

### 1. AIEngine接口 (核心抽象)

```java
public interface AIEngine {
    String getName();
    String getType();
    
    // 统一的聊天接口,不依赖任何特定框架
    Mono<ChatMessage> chat(EngineChatRequest request);
    Flux<String> chatStream(EngineChatRequest request);
    
    boolean isAvailable();
    void initialize();
    void shutdown();
}
```

**关键点:**
- ✅ 完全框架无关
- ✅ 只依赖项目自己的类型 (ChatMessage, EngineChatRequest)
- ✅ 使用Reactor (Mono/Flux) 提供响应式支持

### 2. EngineChatRequest (统一请求格式)

```java
@Data
@Builder
public class EngineChatRequest {
    private List<ChatMessage> messages;
    private String systemPrompt;
    private String model;
    private Double temperature;
    private Integer maxTokens;
    private List<ToolDefinition> tools;
    private Map<String, Object> extraParams; // 引擎特定参数
}
```

**关键点:**
- ✅ 框架无关的请求格式
- ✅ 支持所有AI引擎的通用参数
- ✅ 通过extraParams支持引擎特定参数

### 3. SpringAIEngine (适配器实现)

```java
public class SpringAIEngine implements AIEngine {
    private final ChatModel chatModel; // Spring AI的类型
    private final ChatClient chatClient;
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 转换: EngineChatRequest -> Spring AI的Prompt
        List<Message> messages = convertToSpringAIMessages(request);
        Prompt prompt = new Prompt(messages);
        
        // 调用Spring AI
        ChatResponse response = chatClient.prompt(prompt).call().chatResponse();
        
        // 转换: Spring AI的Response -> ChatMessage
        return Mono.just(convertToChatMessage(response));
    }
}
```

**关键点:**
- ✅ 封装了所有Spring AI相关的代码
- ✅ 外部只看到AIEngine接口
- ✅ 格式转换在适配器内部完成

### 4. CustomAIEngine (自定义引擎示例)

```java
public class CustomAIEngine implements AIEngine {
    private final String apiKey;
    private final String baseUrl;
    // 可以使用任何HTTP客户端: OkHttp, WebClient等
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 直接调用API,不依赖Spring AI
        String responseContent = callCustomAPI(request);
        
        ChatMessage response = ChatMessage.builder()
            .content(responseContent)
            .role(MessageRole.ASSISTANT)
            .build();
        
        return Mono.just(response);
    }
    
    private String callCustomAPI(EngineChatRequest request) {
        // 使用HttpClient直接调用API
        // 或使用官方SDK (OpenAI SDK, Azure SDK等)
        // 或实现自己的协议
    }
}
```

**关键点:**
- ✅ 完全自定义实现
- ✅ 可以使用任何底层库或SDK
- ✅ 不受Spring AI限制

---

## 使用示例

### 配置方式1: 使用Spring AI引擎

```yaml
lightr:
  ai:
    providers:
      - id: openai-gpt4
        type: openai
        apiKey: sk-xxx
        model: gpt-4
        # 默认使用Spring AI引擎
```

### 配置方式2: 使用自定义引擎

```yaml
lightr:
  ai:
    providers:
      - id: my-custom-engine
        type: openai
        apiKey: sk-xxx
        model: gpt-4
        extra:
          engineType: custom  # 指定使用自定义引擎
```

### 代码使用

```java
@Service
public class MyService {
    @Autowired
    private AIEngineRegistry engineRegistry;
    
    public void chat() {
        // 获取引擎 (可以是Spring AI或自定义引擎)
        AIEngine engine = engineRegistry.get("openai-gpt4").orElseThrow();
        
        // 使用统一的接口
        EngineChatRequest request = EngineChatRequest.builder()
            .messages(messages)
            .model("gpt-4")
            .build();
        
        Mono<ChatMessage> response = engine.chat(request);
    }
}
```

**关键点:**
- ✅ 业务代码只依赖AIEngine接口
- ✅ 不关心底层是Spring AI还是自定义实现
- ✅ 可以随时切换引擎

---

## 扩展性

### 添加新引擎只需3步:

#### 1. 实现AIEngine接口

```java
public class AnthropicSDKEngine implements AIEngine {
    private final AnthropicClient client; // Anthropic官方SDK
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 使用Anthropic SDK
        AnthropicResponse response = client.chat(...)
        return Mono.just(convert(response));
    }
}
```

#### 2. 在工厂中注册

```java
// AIEngineFactory.java
private AIEngine createAnthropicEngine(ProviderConfig config) {
    return new AnthropicSDKEngine(config.getApiKey());
}
```

#### 3. 配置使用

```yaml
lightr:
  ai:
    providers:
      - id: claude
        type: anthropic
        extra:
          engineType: anthropic-sdk
```

---

## 多引擎支持场景

### 场景1: 混合使用不同引擎

```java
// Provider 1: 使用Spring AI
AIEngine springAIEngine = new SpringAIEngine(...);

// Provider 2: 使用OpenAI官方SDK
AIEngine openAISDKEngine = new OpenAISDKEngine(...);

// Provider 3: 使用自研模型
AIEngine customEngine = new CustomModelEngine(...);

// 业务代码统一使用AIEngine接口
```

### 场景2: 根据场景选择引擎

```java
public class SmartEngineSelector {
    public AIEngine selectEngine(String requirement) {
        if (requirement.contains("function-call")) {
            // OpenAI官方SDK对function calling支持更好
            return openAISDKEngine;
        } else if (requirement.contains("vision")) {
            // 使用Spring AI的vision支持
            return springAIEngine;
        } else {
            // 使用自定义引擎(可能更便宜)
            return customEngine;
        }
    }
}
```

---

## 对比: 重构前后

### ❌ 重构前 (耦合Spring AI)

```java
// 业务代码直接依赖Spring AI
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;

public class MyService {
    private final ChatClient chatClient; // 绑定到Spring AI
    
    public void chat() {
        // 必须使用Spring AI的方式
        chatClient.prompt(...).call();
    }
}
```

**问题:**
- 无法使用其他AI库
- 无法使用官方SDK
- 无法接入自研模型

### ✅ 重构后 (解耦设计)

```java
// 业务代码只依赖抽象接口
import cn.lightr.ai.core.engine.AIEngine;

public class MyService {
    private final AIEngine engine; // 抽象接口
    
    public void chat() {
        // 统一的调用方式
        engine.chat(request);
    }
}
```

**优势:**
- ✅ 可以使用任何AI库
- ✅ 可以使用官方SDK
- ✅ 可以接入自研模型
- ✅ 可以混合使用多种引擎

---

## 依赖关系

### Spring AI变为可选依赖

```xml
<!-- POM.xml -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-openai</artifactId>
    <optional>true</optional>  <!-- 可选! -->
</dependency>
```

**含义:**
- 如果用户不需要Spring AI引擎,可以不引入这个依赖
- 只有使用SpringAIEngine时才需要
- 其他引擎(CustomEngine, OpenAISDKEngine等)不受影响

---

## 最佳实践

### 1. 引擎选择建议

| 场景 | 推荐引擎 | 原因 |
|-----|---------|------|
| 快速开发,多模型支持 | SpringAIEngine | Spring AI统一接口,支持多种模型 |
| OpenAI特定功能 | OpenAISDKEngine | 官方SDK功能最全 |
| 国内大模型 | CustomEngine | 使用各厂商的SDK |
| 自研模型 | CustomEngine | 完全自定义 |
| 降低成本 | CustomEngine | 直接HTTP调用,无中间层 |

### 2. 迁移策略

如果已有使用Spring AI的代码:

```java
// 第1步: 创建SpringAIEngine包装现有代码
AIEngine engine = new SpringAIEngine(name, existingChatModel);

// 第2步: 逐步替换直接调用
// Before:
chatClient.prompt(...).call();

// After:
engine.chat(EngineChatRequest.builder()...build());

// 第3步: 需要时添加其他引擎
AIEngine customEngine = new CustomAIEngine(...);
```

---

## 总结

### 核心价值

1. **解耦**: Spring AI不再是硬依赖,变成可选的一种实现
2. **灵活**: 可以使用任何AI库、SDK或自研模型
3. **可扩展**: 添加新引擎不影响现有代码
4. **统一**: 业务代码使用统一的接口,不关心底层实现

### 架构原则

- **依赖倒置**: 依赖抽象(AIEngine)而非具体实现(Spring AI)
- **开闭原则**: 
