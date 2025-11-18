# Light AI Starter - 完整流程图

## 📊 核心流程图

```
┌─────────────────────────────────────────────────────────────────┐
│                         用户应用层                                │
│  @Service / @Controller                                         │
│  ┌────────────────────────────────────────────────────────┐    │
│  │  @Autowired LightAIClient                               │    │
│  │  client.chat(ChatRequest) → Mono<ChatMessage>          │    │
│  └────────────────────────────────────────────────────────┘    │
└──────────────────────────────┬──────────────────────────────────┘
                               ↓
┌─────────────────────────────────────────────────────────────────┐
│                    LightAIClient (统一入口)                       │
│  chat(ChatRequest) {                                            │
│    1. 查找Provider配置                                           │
│    2. 获取AIEngine实例                                           │
│    3. 转换请求格式                                               │
│    4. 调用engine.chat()                                         │
│  }                                                              │
└──────────────────────────────┬──────────────────────────────────┘
                               ↓
┌─────────────────────────────────────────────────────────────────┐
│                  配置层 (两个注册表)                              │
│  ┌──────────────────────┐   ┌─────────────────────────┐        │
│  │ ProviderRegistry      │   │ AIEngineRegistry        │        │
│  │ 存储：ProviderConfig   │   │ 存储：AIEngine实例       │        │
│  │ 管理：配置信息         │   │ 管理：引擎实例           │        │
│  └──────────────────────┘   └─────────────────────────┘        │
└──────────────────────────────┬──────────────────────────────────┘
                               ↓
┌─────────────────────────────────────────────────────────────────┐
│                    AIEngine (引擎层)                             │
│  ┌──────────────────────┐   ┌─────────────────────────┐        │
│  │ SpringAIEngine        │   │ CustomAIEngine          │        │
│  │ 适配Spring AI         │   │ 自定义HTTP实现          │        │
│  │                      │   │                         │        │
│  │ chat() {             │   │ chat() {                │        │
│  │   构建ChatOptions     │   │   HTTP POST请求         │        │
│  │   调用ChatModel      │   │   解析响应              │        │
│  │   转换响应           │   │ }                       │        │
│  │ }                    │   │                         │        │
│  └──────────────────────┘   └─────────────────────────┘        │
└──────────────────────────────┬──────────────────────────────────┘
                               ↓
┌─────────────────────────────────────────────────────────────────┐
│              底层实现 (Spring AI / HTTP Client)                  │
│  ┌──────────────────────────────────────────────────┐          │
│  │ Spring AI                                        │          │
│  │  - OpenAiChatModel (gpt-4, deepseek等)          │          │
│  │  - ZhiPuAiChatModel (glm-4)                     │          │
│  │  - AnthropicChatModel (claude)                  │          │
│  └──────────────────────────────────────────────────┘          │
│  ┌──────────────────────────────────────────────────┐          │
│  │ HTTP Client (自定义引擎)                          │          │
│  │  - RestTemplate / WebClient                     │          │
│  │  - 直接调用AI服务的HTTP API                       │          │
│  └──────────────────────────────────────────────────┘          │
└─────────────────────────────────────────────────────────────────┘
```

## 🔄 详细调用流程

### 流程1：正常聊天请求

```
1. 用户代码
   ↓
   ChatRequest request = ChatRequest.builder()
       .providerId("openai-gpt4")
       .messages(List.of(new ChatMessage("user", "Hello")))
       .build();
   
   Mono<ChatMessage> response = lightAIClient.chat(request);

2. LightAIClient.chat()
   ↓
   - 从 ProviderRegistry 获取 ProviderConfig (配置信息)
   - 从 AIEngineRegistry 获取 AIEngine 实例
   - 将 ChatRequest 转换为 EngineChatRequest
   - 调用 engine.chat(engineRequest)

3. SpringAIEngine.chat()
   ↓
   - 转换消息格式 (ChatMessage → Spring AI Message)
   - 使用 ChatOptionsBuilder 构建运行时 ChatOptions
   - 创建 Prompt(messages, options)
   - 调用 chatModel.call(prompt)
   - 转换响应 (ChatResponse → ChatMessage)

4. Spring AI (OpenAiChatModel)
   ↓
   - HTTP POST 到 OpenAI API
   - 获取响应
   - 返回 ChatResponse

5. 返回路径
   ↓
   ChatResponse → ChatMessage → Mono<ChatMessage> → 用户代码
```

### 流程2：动态配置刷新

```
1. 管理员调用刷新接口
   ↓
   POST /api/admin/refresh-providers

2. DynamicProviderManager.refresh()
   ↓
   - 从所有 ProviderConfigSource 加载配置
     ├─ JsonConfigSource.loadConfigs()
     ├─ DatabaseConfigSource.loadConfigs() (如果有)
     └─ 按优先级合并配置
   
   - 对比新旧配置差异
     ├─ 新增的Provider → initializeProvider()
     ├─ 修改的Provider → reloadProvider()
     └─ 删除的Provider → removeProvider()

3. ProviderFactory
   ↓
   initializeProvider(config) {
     - AIEngineFactory.createEngine(config)
     - engine.initialize()
     - AIEngineRegistry.register(id, engine)
     - ProviderRegistry.register(id, config)
   }

4. AIEngineFactory.createEngine()
   ↓
   - 根据 engineType 选择引擎
   - 创建对应的 ChatModel
   - 构建默认 ChatOptions
   - 返回 SpringAIEngine 或 CustomAIEngine

5. 完成
   ↓
   新配置立即生效，无需重启应用
```

## 🏗️ 核心组件关系

### 1. 配置管理层

```
ProviderConfigSource (接口)
    ↓ 实现
┌──────────────────┬──────────────────┬──────────────────┐
│ JsonConfigSource │ DatabaseConfig   │ NacosConfig      │
│                 │ Source           │ Source           │
│ 从JSON文件加载   │ 从数据库加载     │ 从配置中心加载    │
└──────────────────┴──────────────────┴──────────────────┘
                    ↓ 加载配置
         DynamicProviderManager
                    ↓ 管理
    ┌───────────────┴───────────────┐
    ↓                               ↓
ProviderRegistry              ProviderFactory
(存储配置)                    (创建引擎)
```

### 2. 引擎层

```
AIEngine (接口)
    ↓ 实现
┌──────────────────┬──────────────────┐
│ SpringAIEngine   │ CustomAIEngine   │
│                 │                  │
│ 适配Spring AI    │ 自定义HTTP实现   │
│                 │                  │
│ ┌─────────────┐ │ ┌──────────────┐│
│ │ChatOptions  │ │ │RestTemplate  ││
│ │Builder      │ │ │WebClient     ││
│ └─────────────┘ │ └──────────────┘│
│                 │                  │
│ ┌─────────────┐ │                  │
│ │ChatModel    │ │                  │
│ │(Spring AI)  │ │                  │
│ └─────────────┘ │                  │
└──────────────────┴──────────────────┘
         ↓ 注册
  AIEngineRegistry
```

### 3. 参数覆盖流程

```
运行时参数 (EngineChatRequest)
├─ model: "gpt-4-turbo"
├─ temperature: 1.0
└─ maxTokens: 3000
        ↓ 覆盖
默认配置 (ProviderConfig.extra)
├─ model: "gpt-4"
├─ temperature: 0.7
└─ maxTokens: 2000
        ↓ 覆盖
系统默认值 (ChatOptionsBuilder)
├─ temperature: 0.7
└─ maxTokens: 2000
        ↓ 最终生效
ChatOptions (传给Spring AI)
├─ model: "gpt-4-turbo"      (运行时)
├─ temperature: 1.0           (运行时)
└─ maxTokens: 3000            (运行时)
```

## 📝 关键类说明

### 1. LightAIClient
- **职责**：用户的唯一入口
- **方法**：
  - `chat(ChatRequest)` - 同步聊天
  - `chatStream(ChatRequest)` - 流式聊天
- **依赖**：
  - AIEngineRegistry (获取引擎)
  - ProviderRegistry (获取配置)

### 2. AIEngine (接口)
- **职责**：统一的引擎接口
- **方法**：
  - `chat(EngineChatRequest)` - 聊天
  - `chatStream(EngineChatRequest)` - 流式聊天
  - `initialize()` - 初始化
  - `shutdown()` - 关闭
- **实现**：
  - SpringAIEngine (适配Spring AI)
  - CustomAIEngine (自定义HTTP)

### 3. ProviderConfig
- **职责**：Provider配置信息
- **字段**：
  - id (唯一标识)
  - type (openai/deepseek等)
  - model (模型名称)
  - apiKey (API密钥)
  - baseUrl (API地址)
  - extra (额外参数)

### 4. AIEngineFactory
- **职责**：创建AI引擎
- **方法**：
  - `createEngine(ProviderConfig)` - 根据配置创建引擎
- **创建流程**：
  1. 判断引擎类型 (spring-ai / custom)
  2. 创建对应的 ChatModel
  3. 构建默认 ChatOptions
  4. 返回 AIEngine 实例

### 5. ChatOptionsBuilder
- **职责**：构建运行时ChatOptions
- **方法**：
  - `buildChatOptions(ChatModel, EngineChatRequest)` - 构建Options
- **支持**：
  - OpenAiChatOptions
  - ZhiPuAiChatOptions
  - AnthropicChatOptions

### 6. DynamicProviderManager
- **职责**：动态配置管理
- **方法**：
  - `refresh()` - 全量刷新
  - `refreshProvider(id)` - 刷新单个Provider
- **功能**：
  - 加载配置
  - 对比差异
  - 增量更新

## 🎯 使用场景流程

### 场景1：基本聊天

```
1. 配置Provider (ai-providers.json)
   {
     "id": "openai-gpt4",
     "type": "openai",
     "model": "gpt-4",
     "apiKey": "sk-xxx"
   }

2. 应用启动
   ↓
   - JsonConfigSource 加载配置
   - DynamicProviderManager 初始化Provider
   - AIEngineFactory 创建 SpringAIEngine
   - 注册到 AIEngineRegistry

3. 用户调用
   ↓
   ChatRequest request = ChatRequest.builder()
       .providerId("openai-gpt4")
       .messages(List.of(new ChatMessage("user", "Hello")))
       .build();
   
   ChatMessage response = client.chat(request).block();

4. 内部流程
   ↓
   LightAIClient → SpringAIEngine → OpenAiChatModel → OpenAI API
   
5. 返回响应
   ↓
   ChatMessage{content="Hello! How can I help you?"}
```

### 场景2：运行时切换模型

```
1. 默认使用 gpt-4
   ↓
   ProviderConfig: model="gpt-4"

2. 临时使用 gpt-4-turbo
   ↓
   EngineChatRequest request = EngineChatRequest.builder()
       .model("gpt-4-turbo")  // 运行时覆盖
       .temperature(1.0)
       .build();

3. ChatOptionsBuilder 构建 Options
   ↓
   OpenAiChatOptions {
     model: "gpt-4-turbo",  // 使用运行时参数
     temperature: 1.0
   }

4. 调用 OpenAI API
   ↓
   使用 gpt-4-turbo 模型

5. 下次请求仍使用默认 gpt-4
   ↓
   运行时参数不影响配置
```

### 场景3：配置刷新

```
1. 修改配置文件
   ↓
   ai-providers.json:
   - 修改 model: "gpt-4" → "gpt-4-turbo"
   - 修改 temperature: 0.7 → 0.8

2. 调用刷新接口
   ↓
   POST /api/admin/refresh-providers

3. DynamicProviderManager.refresh()
   ↓
   - 加载新配置
   - 对比差异: model和temperature都变了
   - 调用 ProviderFactory.reloadProvider()

4. ProviderFactory.reloadProvider()
   ↓
   - 移除旧的 AIEngine
   - 创建新的 AIEngine (新模型、新参数)
   - 重新注册

5. 立即生效
   ↓
   下一次聊天请求使用新配置
   无需重启应用
```

## 📦 目录结构

```
src/main/java/cn/lightr/ai/
├── core/
│   ├── client/                    # 用户入口
│   │   ├── LightAIClient.java     # 统一客户端
│   │   └── ChatRequest.java       # 请求格式
│   │
│   ├── config/                    # 配置层
│   │   ├── ProviderConfig.java    # Provider配置
│   │   └── source/                # 配置源
│   │       ├── ProviderConfigSource.java    # 配置源接口
│   │       ├── JsonConfigSource.java        # JSON配置源
│   │       └── DynamicProviderManager.java  # 动态管理器
│   │
│   ├── engine/                    # 引擎层
│   │   ├── AIEngine.java          # 引擎接口
│   │   ├── AIEngineFactory.java   # 引擎工厂
│   │   ├── AIEngineRegistry.java  # 引擎注册表
│   │   ├── EngineChatRequest.java # 引擎请求格式
│   │   ├── springai/              # Spring AI适配器
│   │   │   ├── SpringAIEngine.java
│   │   │   └── ChatOptionsBuilder.java
│   │   └── custom/                # 自定义引擎
│   │       └── CustomAIEngine.java
│   │
│   ├── provider/                  # Provider管理
│   │   ├── ProviderFactory.java   # Provider工厂
│   │   └── ProviderRegistry.java  # Provider注册表
│   │
│   ├── message/                   # 消息模型
│   │   └── ChatMessage.java
│   │
│   └── middleware/                # 中间件
│       ├── Middleware.java
│       └── MiddlewareChain.java
│
└── resources/
    ├── ai-providers.json          # Provider配置文件
    └── META-INF/spring/
        └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

## 🔍 关键流程图例

### 初始化流程

```
应用启动
    ↓
JsonConfigSource.loadConfigs()
    ↓ 返回 List<ProviderConfig>
DynamicProviderManager.refresh()
    ↓ 遍历配置
ProviderFactory.initializeProvider()
    ↓
AIEngineFactory.createEngine()
    ├─ createSpringAIEngine()
    │   ├─ createSpringAIChatModel()
    │   │   └─ new OpenAiChatModel(api, options)
    │   └─ new SpringAIEngine(id, chatModel)
    │
    └─ createCustomEngine()
        └─ new CustomAIEngine(id, apiKey, baseUrl, model)
    ↓
AIEngineRegistry.register(id, engine)
ProviderRegistry.register(id, config)
    ↓
初始化完成
```

## 💡 设计原则总结

1. **单一入口**：LightAIClient 是用户唯一需要的类
2. **依赖倒置**：依赖 AIEngine 接口，而非具体实现
3. **职责分离**：
   - Registry 管理存储
   - Factory 负责创建
   - Manager 管理生命周期
4. **可扩展性**：
   - 新增AI引擎：实现 AIEngine 接口
   - 新增配置源：实现 ProviderConfigSource 接口
5. **运行时配置**：
   - 配置可以动态刷新
   - 参数可以运行时覆盖

希望这个流程图能帮助你理清整个项目的架构！
