# Light AI Starter 架构概览

## 架构理念

**LightAIClient 是框架的唯一统一入口**，对外提供一致的API接口。底层通过AIEngine抽象层实现多引擎支持，确保框架可以灵活接入任何AI服务提供商。

## 架构分层

```
┌─────────────────────────────────────────────────────┐
│              应用层 (User Application)              │
│                                                      │
│  @Autowired                                         │
│  private LightAIClient client;                      │
│                                                      │
│  client.chat(request);  // 统一API                  │
└─────────────────────────────────────────────────────┘
                          ↓
┌─────────────────────────────────────────────────────┐
│           统一客户端层 (LightAIClient)               │
│  • 对外提供统一API                                   │
│  • 管理对话上下文                                    │
│  • 执行中间件链                                      │
│  • 协调各组件工作                                    │
└─────────────────────────────────────────────────────┘
                          ↓
┌─────────────────────────────────────────────────────┐
│         引擎抽象层 (AIEngine Interface)              │
│  • 定义统一的引擎接口                                │
│  • 屏蔽底层实现差异                                  │
│  • 支持多引擎管理                                    │
└─────────────────────────────────────────────────────┘
                          ↓
┌──────────────┬──────────────┬──────────────┬────────┐
│ Spring AI    │  OpenAI SDK  │  自定义HTTP   │ 其他   │
│   Engine     │    Engine    │    Engine    │ Engine │
│              │              │              │        │
│ 适配Spring   │  适配OpenAI  │  直接HTTP    │  ...   │
│ AI框架       │  官方SDK     │  调用        │        │
└──────────────┴──────────────┴──────────────┴────────┘
```

## 核心组件

### 1. LightAIClient (统一入口)

**职责**：
- 对外提供统一的、框架无关的API
- 管理请求的完整生命周期
- 协调各个组件（Engine、Registry、Middleware）
- 提供对话上下文管理

**核心方法**：
```java
// 基础聊天
Mono<ChatMessage> chat(ChatRequest request);

// 流式聊天
Flux<String> chatStream(ChatRequest request);

// 对话上下文聊天
Mono<ChatMessage> chatWithConversation(Conversation conversation, String userMessage);

// 检查可用性
boolean isProviderAvailable(String providerId);
List<String> getAvailableProviders();
```

### 2. AIEngine (引擎抽象)

**职责**：
- 定义统一的AI引擎接口
- 屏蔽不同AI服务的实现差异
- 提供标准的请求/响应格式

**核心接口**：
```java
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

### 3. AIEngineRegistry (引擎注册表)

**职责**：
- 管理所有引擎实例
- 提供引擎查找和注册
- 维护引擎生命周期

### 4. ProviderRegistry (Provider配置注册表)

**职责**：
- 管理Provider配置
- 提供配置查询

### 5. MiddlewareManager (中间件管理器)

**职责**：
- 管理请求处理中间件链
- 支持请求预处理和响应后处理
- 实现AOP式的功能增强（日志、监控、限流等）

## 请求处理流程

```
用户请求
    ↓
1. LightAIClient.chat(request)
    ↓
2. 查找Provider配置 (ProviderRegistry)
    ↓
3. 获取AI引擎实例 (AIEngineRegistry)
    ↓
4. 构建中间件上下文 (MiddlewareContext)
    ↓
5. 执行中间件链 (MiddlewareManager)
    ↓
6. 转换为引擎请求 (EngineChatRequest)
    ↓
7. 调用AI引擎 (AIEngine.chat)
    ↓
8. 引擎内部处理:
   - SpringAIEngine: 调用Spring AI API
   - CustomEngine: 调用自定义实现
   - OpenAIEngine: 调用OpenAI SDK
    ↓
9. 返回统一格式响应 (ChatMessage)
    ↓
10. 中间件后处理
    ↓
11. 返回给用户
```

## 配置示例

### application.yml
```yaml
lightr:
  ai:
    providers:
      # OpenAI Provider (使用Spring AI引擎)
      - id: openai-gpt4
        type: openai
        model: gpt-4
        apiKey: ${OPENAI_API_KEY}
        extra:
          engineType: spring-ai  # 指定引擎类型
          
      # 自定义Provider (使用自定义HTTP引擎)
      - id: custom-llm
        type: custom
        model: custom-model-v1
        baseUrl: https://api.custom.com
        apiKey: ${CUSTOM_API_KEY}
        extra:
          engineType: custom
          
      # OpenAI官方SDK (使用OpenAI SDK引擎)
      - id: openai-sdk
        type: openai
        model: gpt-3.5-turbo
        apiKey: ${OPENAI_API_KEY}
        extra:
          engineType: openai-sdk
```

## 使用示例

### 1. 基础使用

```java
@Service
public class MyService {
    
    @Autowired
    private LightAIClient client;
    
    public void chat() {
        // 构建请求
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(
                ChatMessage.user("你好，介绍一下自己")
            ))
            .build();
        
        // 发送请求（统一入口）
        ChatMessage response = client.chat(request).block();
        System.out.println(response.getContent());
    }
}
```

### 2. 流式响应

```java
public void chatStream() {
    ChatRequest request = ChatRequest.builder()
        .providerId("openai-gpt4")
        .messages(List.of(
            ChatMessage.user("写一首诗")
        ))
        .build();
    
    // 流式输出（统一入口）
    client.chatStream(request)
        .subscribe(chunk -> System.out.print(chunk));
}
```

### 3. 对话上下文

```java
public void conversationChat() {
    // 创建对话
    Conversation conversation = Conversation.builder()
        .providerId("openai-gpt4")
        .systemPrompt("你是一个helpful助手")
        .build();
    
    // 多轮对话（统一入口）
    client.chatWithConversation(conversation, "第一个问题")
        .flatMap(resp -> {
            System.out.println("AI: " + resp.getContent());
            return client.chatWithConversation(conversation, "第二个问题");
        })
        .subscribe(resp -> {
            System.out.println("AI: " + resp.getContent());
        });
}
```

### 4. 切换引擎

```java
public void switchEngine() {
    // 使用Spring AI引擎
    ChatRequest req1 = ChatRequest.builder()
        .providerId("openai-gpt4")  // 配置为spring-ai引擎
        .messages(List.of(ChatMessage.user("测试")))
        .build();
    client.chat(req1).block();
    
    // 使用自定义引擎
    ChatRequest req2 = ChatRequest.builder()
        .providerId("custom-llm")  // 配置为custom引擎
        .messages(List.of(ChatMessage.user("测试")))
        .build();
    client.chat(req2).block();
    
    // API完全一致，无需修改代码！
}
```

## 扩展点

### 1. 添加新的AI引擎

实现`AIEngine`接口：

```java
public class MyCustomEngine implements AIEngine {
    
    @Override
    public Mono<ChatMessage> chat(EngineChatRequest request) {
        // 实现自定义逻辑
        // 可以使用任何HTTP客户端、SDK或直接调用
        return Mono.just(ChatMessage.builder()
            .content("自定义响应")
            .build());
    }
    
    // 实现其他接口方法...
}
```

注册引擎：

```java
@Configuration
public class MyEngineConfig {
    
    @Bean
    public AIEngine myCustomEngine() {
        return new MyCustomEngine();
    }
}
```

### 2. 添加中间件

实现`Middleware`接口：

```java
@Component
public class LoggingMiddleware implements Middleware<ChatMessage> {
    
    @Override
    public Mono<ChatMessage> process(
            MiddlewareContext context, 
            MiddlewareChain<ChatMessage> chain) {
        
        log.info("请求: {}", context.getMessages());
        
        return chain.next(context)
            .doOnSuccess(resp -> {
                log.info("响应: {}", resp.getContent());
            });
    }
}
```

## 关键优势

### 1. 统一入口
- **一个类解决所有问题**：`LightAIClient`是用户唯一需要注入的类
- **API一致性**：无论底层使用哪个引擎，API始终一致
- **易于理解**：清晰的职责划分，降低学习成本

### 2. 多引擎支持
- **引擎可插拔**：通过配置切换，无需修改代码
- **框架无关**：不强依赖任何AI框架
- **灵活扩展**：轻松添加新引擎

### 3. 解耦设计
- **依赖倒置**：依赖抽象而非具体实现
- **单一职责**：每个组件职责明确
- **高内聚低耦合**：组件间松散耦合

### 4. 开发友好
- **自动配置**：Spring Boot自动装配
- **类型安全**：强类型API
- **响应式支持**：基于Reactor的异步编程

## 对比传统设计

### 传统设计（耦合Spring AI）
```java
// ❌ 直接依赖Spring AI
@Autowired
private ChatClient chatClient;  // Spring AI的类

public void chat() {
    chatClient.prompt("hello").call();  // Spring AI的API
}
```

**问题**：
- 强依赖Spring AI框架
- 无法使用其他AI服务
- API由Spring AI决定

### 新设计（LightAIClient统一入口）
```java
// ✅ 统一入口
@Autowired
private LightAIClient client;  // Light AI的统一客户端

public void chat() {
    client.chat(request).block();  // 统一API
}
```

**优势**：
- 框架无关的统一API
- 支持任意AI服务
- 可以随时切换底层实现

## 总结

**LightAIClient作为统一入口的架构**实现了：

1. **对外统一**：用户只需要知道`LightAIClient`
2. **对内灵活**：底层可以使用任何AI引擎
3. **易于扩展**：新增引擎不影响用户代码
4. **解耦设计**：各层职责清晰，依赖抽象

这种架构确保了框架的**长期可维护性**和**灵活性**，同时为用户提供了**简单一致**的使用体验。
