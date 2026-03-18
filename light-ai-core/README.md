# light-ai-core 快速入门

## 简介

`light-ai-core` 是 light-ai 框架的核心模块，提供统一的 AI 对话能力，支持多 Provider 管理、中间件扩展、流式响应、工具调用等功能。

**核心特性：**
- 统一客户端 `LightAIClient`，屏蔽底层 AI 引擎差异
- 多 Provider 管理，支持 OpenAI、智谱AI、DeepSeek、Moonshot、Ollama 及任意 OpenAI 兼容接口
- 流式响应支持，含推理内容（reasoning_content）提取（适用于 o1/o3/deepseek-r1 等推理模型）
- 工具调用（Function Calling）完整支持
- 责任链中间件体系（日志、重试、限流、自定义）
- 两种配置源：YAML 内嵌配置 / JSON 文件配置
- 生产级 HTTP 客户端（Reactor Netty，连接池、超时、代理、HTTP/2）
- 动态 Provider 管理，支持运行时热更新

---

## 目录

1. [引入依赖](#引入依赖)
2. [快速开始](#快速开始)
3. [Provider 配置详解](#provider-配置详解)
4. [对话示例](#对话示例)
5. [流式对话详解](#流式对话详解)
6. [Provider 管理](#provider-管理)
7. [工具调用](#工具调用)
8. [中间件配置](#中间件配置)
9. [请求日志持久化](#请求日志持久化)
10. [完整配置参考](#完整配置参考)
11. [架构概览](#架构概览)

---

## 引入依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-core</artifactId>
    <version>${light-ai.version}</version>
</dependency>
```

---

## 快速开始

### 第一步：配置 Provider

支持两种配置方式，**YAML 优先级高于 JSON 文件**。

#### 方式一：YAML 配置（推荐）

在 `application.yml` 中直接配置：

```yaml
lightr:
  ai:
    providers:
      openai:
        id: openai
        type: openai
        name: OpenAI
        base-url: https://api.openai.com/v1
        api-key: sk-xxxxxxxxxxxxxxxx
        model: gpt-4o
        enabled: true
        engine-type: spring-ai

      zhipu:
        id: zhipu
        type: zhipu
        name: 智谱AI
        base-url: https://open.bigmodel.cn/api/paas/v4
        api-key: your-zhipu-api-key
        model: glm-4
        enabled: true
        engine-type: spring-ai
```

#### 方式二：JSON 文件配置

在 `src/main/resources` 下创建 `ai-providers.json`：

```json
{
  "providers": [
    {
      "id": "openai",
      "type": "openai",
      "name": "OpenAI",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "sk-xxxxxxxxxxxxxxxx",
      "model": "gpt-4o",
      "enabled": true,
      "engineType": "spring-ai"
    }
  ]
}
```

配置文件路径默认为 `classpath:ai-providers.json`，可通过以下配置修改：

```yaml
lightr:
  ai:
    config:
      file: classpath:ai-providers.json   # 支持 classpath: 和 file: 前缀
```

---

### 第二步：注入并使用 LightAIClient

```java
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.message.ReqMessage;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;

import java.util.List;

@Service
public class AiService {

    private final LightAIClient client;

    public AiService(LightAIClient client) {
        this.client = client;
    }

    // 最简单的对话
    public String simpleChat(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chat(request)
                .map(msg -> msg.getChoices().get(0).getMessage().getContent())
                .block();
    }

    // 带系统提示词的对话
    public String chatWithSystem(String systemPrompt, String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .systemPrompt(systemPrompt)
                .messages(List.of(ReqMessage.user(userMessage)))
                .model("gpt-4o")          // 覆盖 Provider 默认模型
                .maxTokens(2048)
                .build();

        return client.chat(request)
                .map(msg -> msg.getChoices().get(0).getMessage().getContent())
                .block();
    }
}
```

---

## Provider 配置详解

### 核心参数

| 参数（YAML）| JSON 字段 | 类型 | 默认值 | 必填 | 说明 |
|---|---|---|---|---|---|
| `id` | `id` | String | — | ✅ | Provider 唯一标识，全局唯一 |
| `type` | `type` | String | — | ✅ | Provider 类型：`openai` / `zhipu` / `deepseek` / `moonshot` / `anthropic` |
| `name` | `name` | String | — | — | 显示名称，仅用于标识 |
| `base-url` | `baseUrl` | String | — | ✅ | API 基础 URL |
| `completions-path` | `completionsPath` | String | null | — | 自定义补全接口后缀路径 |
| `api-key` | `apiKey` | String | — | ✅ | API 密钥 |
| `model` | `model` | String | — | ✅ | 默认模型名称 |
| `enabled` | `enabled` | Boolean | `true` | — | 是否启用该 Provider |
| `aliases` | `aliases` | List<String> | null | — | Provider 别名，可通过别名路由 |
| `engine-type` | `engineType` | String | `spring-ai` | — | 引擎类型：`spring-ai` / `custom` |
| `max-retries` | `maxRetries` | Integer | `3` | — | 最大重试次数 |
| `stream` | `stream` | Boolean | `true` | — | 是否支持流式响应 |
| `functions` | `functions` | Boolean | `true` | — | 是否支持函数调用（工具调用） |
| `vision` | `vision` | Boolean | `false` | — | 是否支持图片输入 |

### 常用 Provider 配置示例

#### OpenAI

```yaml
lightr:
  ai:
    providers:
      openai:
        id: openai
        type: openai
        name: OpenAI
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        enabled: true
        engine-type: spring-ai
```

#### 智谱 AI (Zhipu)

```yaml
lightr:
  ai:
    providers:
      zhipu:
        id: zhipu
        type: zhipu
        name: 智谱AI
        base-url: https://open.bigmodel.cn/api/paas/v4
        api-key: ${ZHIPU_API_KEY}
        model: glm-4
        enabled: true
        engine-type: spring-ai
```

#### DeepSeek

```yaml
lightr:
  ai:
    providers:
      deepseek:
        id: deepseek
        type: openai
        name: DeepSeek
        base-url: https://api.deepseek.com/v1
        api-key: ${DEEPSEEK_API_KEY}
        model: deepseek-chat
        enabled: true
        engine-type: spring-ai
```

#### Moonshot (月之暗面)

```yaml
lightr:
  ai:
    providers:
      moonshot:
        id: moonshot
        type: openai
        name: Moonshot
        base-url: https://api.moonshot.cn/v1
        api-key: ${MOONSHOT_API_KEY}
        model: moonshot-v1-8k
        enabled: true
        engine-type: spring-ai
```

#### Ollama (本地部署)

```yaml
lightr:
  ai:
    providers:
      ollama:
        id: ollama
        type: openai
        name: Ollama 本地
        base-url: http://localhost:11434/v1
        api-key: ollama          # 本地部署填任意非空值
        model: llama3
        enabled: true
        engine-type: spring-ai
```

### 别名路由

配置别名后，可通过别名 ID 访问同一个 Provider，适用于按业务线路由的场景：

```yaml
lightr:
  ai:
    providers:
      openai-main:
        id: openai-main
        type: openai
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        aliases:
          - gpt4          # 可通过 "gpt4" 访问此 Provider
          - chat-default  # 也可通过 "chat-default" 访问
```

```java
// 以下三种写法等价
client.chat(ChatRequest.builder().providerId("openai-main").build());
client.chat(ChatRequest.builder().providerId("gpt4").build());
client.chat(ChatRequest.builder().providerId("chat-default").build());
```

### 代理配置

```yaml
lightr:
  ai:
    providers:
      openai:
        proxy:
          host: 127.0.0.1
          port: 7890
          protocol: http       # http / https / socks5
          username: user       # 代理认证（可选）
          password: pass
          insecure: false      # 是否跳过 SSL 证书验证
```

### HTTP 客户端完整配置

| 参数 | JSON 字段 | 默认值 | 推荐值 | 说明 |
|---|---|---|---|---|
| `connect-timeout` | `connectTimeout` | 10000 | 5000~10000 | 连接超时（ms） |
| `read-timeout` | `readTimeout` | 180000 | 30000~180000 | 读超时（ms） |
| `write-timeout` | `writeTimeout` | 30000 | 30000~60000 | 写超时（ms） |
| `response-timeout` | `responseTimeout` | 300000 | 60000~300000 | 响应超时（ms），流式请求建议设大 |
| `max-connections` | `maxConnections` | 500 | 100~500 | 连接池最大连接数 |
| `max-connections-per-host` | `maxConnectionsPerHost` | 50 | 50~100 | 每个主机最大连接数 |
| `pending-acquire-timeout` | `pendingAcquireTimeout` | 10000 | 5000~10000 | 等待连接的最大时间（ms） |
| `max-pending-acquires` | `maxPendingAcquires` | 1000 | 1000~5000 | 连接池最大挂起请求数 |
| `max-idle-time` | `maxIdleTime` | 300000 | 60000~300000 | 空闲连接超时（ms） |
| `max-life-time` | `maxLifeTime` | 1800000 | 600000~1800000 | 连接最大生命周期（ms） |
| `eviction-interval` | `evictionInterval` | 60000 | 30000~60000 | 连接池驱逐器运行间隔（ms） |
| `keep-alive` | `keepAlive` | true | true | 启用 TCP KeepAlive |
| `tcp-no-delay` | `tcpNoDelay` | true | true | 禁用 Nagle 算法，减少延迟 |
| `metrics-enabled` | `metricsEnabled` | true | true | 启用连接池指标监控 |
| `http2-enabled` | `http2Enabled` | false | false | 启用 HTTP/2（大多数 AI API 使用 HTTP/1.1） |
| `wiretap` | `wiretap` | false | false | 启用网络层日志（仅调试用，生产关闭） |
| `pool-enabled` | `poolEnabled` | true | true | 启用连接池 |
| `follow-redirect` | `followRedirect` | true | true | 跟随 HTTP 重定向 |
| `compress` | `compress` | true | true | 启用请求/响应压缩 |

**完整 YAML 示例：**

```yaml
lightr:
  ai:
    providers:
      openai:
        id: openai
        type: openai
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        http-client:
          # 超时设置
          connect-timeout: 10000
          read-timeout: 180000
          write-timeout: 30000
          response-timeout: 300000
          # 连接池
          pool-enabled: true
          max-connections: 500
          max-connections-per-host: 50
          pending-acquire-timeout: 10000
          max-pending-acquires: 1000
          max-idle-time: 300000
          max-life-time: 1800000
          eviction-interval: 60000
          # TCP 选项
          keep-alive: true
          tcp-no-delay: true
          # 功能开关
          compress: true
          follow-redirect: true
          metrics-enabled: true
          http2-enabled: false
          wiretap: false          # 仅调试时开启
```

---

## 对话示例

### ChatRequest 参数说明

| 参数 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `providerId` | String | 必填 | Provider ID，与配置中的 id 对应 |
| `messages` | List<ReqMessage> | 必填 | 消息列表 |
| `systemPrompt` | String | null | 系统提示词 |
| `model` | String | null | 模型名称，为空时使用 Provider 默认模型 |
| `temperature` | Double | 0.7 | 温度参数（0.0 ~ 2.0） |
| `maxTokens` | Integer | 0 | 最大 Token 数，0 表示不限制 |
| `topP` | Double | null | Top-P 采样 |
| `frequencyPenalty` | Double | null | 频率惩罚（-2.0 ~ 2.0） |
| `presencePenalty` | Double | null | 存在惩罚（-2.0 ~ 2.0） |
| `tools` | List<ToolDefinition> | null | 工具列表（函数调用） |
| `thinking` | Boolean | null | 是否启用推理模式（o1/o3/deepseek-r1） |
| `extraBody` | Map | null | 传递给模型 API 的额外请求体参数 |
| `extraArgs` | Map | null | 引擎自定义参数 |

### 非流式对话示例

#### 最简单的对话

```java
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.message.ReqMessage;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SimpleChatService {

    private final LightAIClient client;

    public SimpleChatService(LightAIClient client) {
        this.client = client;
    }

    /**
     * 最简单的单轮对话
     */
    public String simpleChat(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chat(request)
                .map(response -> response.getChoices().get(0).getMessage().getContent())
                .block();
    }
}
```

#### 带系统提示词的对话

```java
/**
 * 带系统提示词的对话
 */
public String chatWithSystemPrompt(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .systemPrompt("你是一个专业的 Java 开发专家，擅长解答 Spring Boot 相关问题。")
            .messages(List.of(ReqMessage.user(userMessage)))
            .temperature(0.7)
            .maxTokens(2048)
            .build();

    return client.chat(request)
            .map(response -> response.getChoices().get(0).getMessage().getContent())
            .block();
}
```

#### 多轮对话

```java
/**
 * 多轮对话示例
 */
public String multiTurnChat(List<ReqMessage> history, String newMessage) {
    // 复制历史消息并添加新消息
    List<ReqMessage> messages = new ArrayList<>(history);
    messages.add(ReqMessage.user(newMessage));

    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(messages)
            .build();

    return client.chat(request)
            .map(response -> response.getChoices().get(0).getMessage().getContent())
            .block();
}

// 使用示例
public void chatExample() {
    List<ReqMessage> history = new ArrayList<>();
    
    // 第一轮
    String response1 = multiTurnChat(history, "什么是 Spring Boot？");
    history.add(ReqMessage.user("什么是 Spring Boot？"));
    history.add(ReqMessage.assistant(response1));
    
    // 第二轮
    String response2 = multiTurnChat(history, "它有什么优点？");
    System.out.println(response2);
}
```

#### 指定模型和参数

```java
/**
 * 使用特定模型和自定义参数
 */
public String chatWithCustomParams(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .model("gpt-4o-mini")           // 指定模型
            .systemPrompt("你是一个简洁的助手。")
            .messages(List.of(ReqMessage.user(userMessage)))
            .temperature(0.3)               // 低温度，更确定性的回答
            .maxTokens(1024)                // 限制输出长度
            .topP(0.9)                      // Top-P 采样
            .frequencyPenalty(0.5)          // 频率惩罚
            .presencePenalty(0.5)           // 存在惩罚
            .build();

    return client.chat(request)
            .map(response -> response.getChoices().get(0).getMessage().getContent())
            .block();
}
```

#### 异步非阻塞对话

```java
import reactor.core.publisher.Mono;

/**
 * 异步非阻塞对话
 */
public Mono<String> chatAsync(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(userMessage)))
            .build();

    return client.chat(request)
            .map(response -> response.getChoices().get(0).getMessage().getContent());
}

// 使用示例
public void asyncExample() {
    chatAsync("你好")
            .subscribe(
                    response -> System.out.println("AI: " + response),
                    error -> System.err.println("Error: " + error.getMessage())
            );
}
```

#### 获取完整响应信息

```java
import cn.lightr.ai.core.message.ChatMessage;

/**
 * 获取完整的响应信息（包括 token 使用量）
 */
public void chatWithFullResponse(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(userMessage)))
            .build();

    client.chat(request)
            .doOnNext(response -> {
                // 获取回复内容
                String content = response.getChoices().get(0).getMessage().getContent();
                System.out.println("内容: " + content);
                
                // 获取 Token 使用量
                if (response.getUsage() != null) {
                    System.out.println("Prompt Tokens: " + response.getUsage().getPromptTokens());
                    System.out.println("Completion Tokens: " + response.getUsage().getCompletionTokens());
                    System.out.println("Total Tokens: " + response.getUsage().getTotalTokens());
                }
                
                // 获取模型信息
                System.out.println("模型: " + response.getModel());
                System.out.println("响应 ID: " + response.getId());
            })
            .block();
}
```

---

## 流式对话详解

### 推荐用法：返回 Flux<StreamChunk>

**这是流式对话的推荐用法**，直接返回 `Flux<StreamChunk>` 给调用方，让调用方灵活处理流数据：

```java
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.message.ReqMessage;
import cn.lightr.ai.core.message.StreamChunk;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;

@Service
public class StreamChatService {

    private final LightAIClient client;

    public StreamChatService(LightAIClient client) {
        this.client = client;
    }

    /**
     * 推荐用法：返回 Flux<StreamChunk>
     * 让调用方灵活处理流数据，支持响应式编程
     */
    public Flux<StreamChunk> chatStream(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chatStream(request);
    }

    /**
     * 带系统提示词的流式对话
     */
    public Flux<StreamChunk> chatStreamWithSystem(String systemPrompt, String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .systemPrompt(systemPrompt)
                .messages(List.of(ReqMessage.user(userMessage)))
                .temperature(0.7)
                .build();

        return client.chatStream(request);
    }

    /**
     * 多轮对话的流式输出
     */
    public Flux<StreamChunk> chatStreamWithHistory(List<ReqMessage> history, String newMessage) {
        List<ReqMessage> messages = new ArrayList<>(history);
        messages.add(ReqMessage.user(newMessage));

        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(messages)
                .build();

        return client.chatStream(request);
    }
}

// ============ 使用示例 ============

@RestController
@RequestMapping("/api/ai")
public class AIController {

    private final StreamChatService streamChatService;

    public AIController(StreamChatService streamChatService) {
        this.streamChatService = streamChatService;
    }

    /**
     * SSE 流式对话接口 - 直接返回 Flux<StreamChunk>
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<StreamChunk> streamChat(@RequestBody String userMessage) {
        // 直接返回 Flux<StreamChunk>，Spring WebFlux 会自动处理 SSE 格式
        return streamChatService.chatStream(userMessage);
    }

    /**
     * 处理流数据并转换为字符串流
     */
    @PostMapping(value = "/chat/stream-text", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChatText(@RequestBody String userMessage) {
        return streamChatService.chatStream(userMessage)
                .filter(chunk -> chunk.getChoices() != null && !chunk.getChoices().isEmpty())
                .map(chunk -> chunk.getChoices().get(0).getDelta().getContent())
                .filter(content -> content != null && !content.isEmpty());
    }

    /**
     * 客户端主动消费流数据
     */
    @GetMapping("/chat/consume")
    public Mono<String> consumeStream() {
        return streamChatService.chatStream("你好")
                .filter(chunk -> chunk.getChoices() != null && !chunk.getChoices().isEmpty())
                .map(chunk -> chunk.getChoices().get(0).getDelta().getContent())
                .filter(content -> content != null && !content.isEmpty())
                .collect(StringBuilder::new, StringBuilder::append)
                .map(StringBuilder::toString);
    }
}
```

**使用 `Flux<StreamChunk>` 的优势：**
- **灵活性**：调用方决定如何处理流数据（实时显示、存储、转换等）
- **响应式**：完美支持 Spring WebFlux 的响应式编程模型
- **可组合**：可以链式调用 `map`、`filter`、`flatMap` 等操作符
- **背压支持**：自动处理生产者和消费者速度不匹配的问题
- **取消支持**：客户端断开时自动取消流，节省资源

---

### 基础流式对话（在 Service 层消费）

如果需要在 Service 层直接消费流数据（如输出到控制台或日志）：

```java
/**
 * 基础流式对话 - 在 Service 层消费流
 */
public void streamChatAndPrint(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(userMessage)))
            .build();

    client.chatStream(request)
            .filter(chunk -> chunk.getChoices() != null && !chunk.getChoices().isEmpty())
            .map(chunk -> chunk.getChoices().get(0).getDelta().getContent())
            .filter(content -> content != null && !content.isEmpty())
            .doOnNext(content -> System.out.print(content))  // 实时输出
            .doOnComplete(() -> System.out.println("\n--- 流结束 ---"))
            .doOnError(error -> System.err.println("错误: " + error.getMessage()))
            .blockLast();
}
```

### 带推理内容的流式对话（DeepSeek-R1 / O1 / O3）

```java
/**
 * 流式对话（含推理内容，适用于 o1/o3/deepseek-r1 等推理模型）
 */
public void streamWithReasoning(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("deepseek")          // 使用支持推理的 Provider
            .messages(List.of(ReqMessage.user(userMessage)))
            .thinking(true)                  // 启用推理模式
            .build();

    StringBuilder reasoning = new StringBuilder();
    StringBuilder content = new StringBuilder();

    client.chatStream(request)
            .doOnNext(chunk -> {
                if (chunk.isDoneChunk()) {
                    // 流结束
                    System.out.println("\n=== 推理过程 ===");
                    System.out.println(reasoning.toString());
                    System.out.println("\n=== 最终回答 ===");
                    System.out.println(content.toString());
                } else if (chunk.isReasoningChunk()) {
                    // 推理内容块
                    String reasoningContent = chunk.getReasoningContent();
                    reasoning.append(reasoningContent);
                    System.out.print("[思考] " + reasoningContent);
                } else if (chunk.getChoices() != null && !chunk.getChoices().isEmpty()) {
                    // 普通内容块
                    String text = chunk.getChoices().get(0).getDelta().getContent();
                    if (text != null && !text.isEmpty()) {
                        content.append(text);
                        System.out.print(text);
                    }
                }
            })
            .doOnError(error -> System.err.println("流式错误: " + error.getMessage()))
            .blockLast();
}
```

### 完整的流式对话处理

```java
/**
 * 完整的流式对话处理，包含所有事件类型
 */
public void fullStreamChat(String userMessage) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(userMessage)))
            .build();

    client.chatStream(request)
            .doOnNext(chunk -> {
                // 处理不同类型的流块
                if (chunk.isDoneChunk()) {
                    // 流结束标志 [DONE]
                    System.out.println("\n--- 流结束 ---");
                    
                    // 获取最终 Token 使用量
                    if (chunk.getUsage() != null) {
                        System.out.println("总 Token: " + chunk.getUsage().getTotalTokens());
                    }
                } else if (chunk.isReasoningChunk()) {
                    // 推理内容块（deepseek-r1 / o1 等推理模型）
                    System.out.print("[思考] " + chunk.getReasoningContent());
                } else if (chunk.isFirstChunk()) {
                    // 第一个内容块（可用于计算首 Token 延迟）
                    String content = chunk.getChoices().get(0).getDelta().getContent();
                    System.out.print("[首Token] " + content);
                } else {
                    // 普通内容块
                    String content = chunk.getChoices().get(0).getDelta().getContent();
                    if (content != null && !content.isEmpty()) {
                        System.out.print(content);
                    }
                }
            })
            .doOnComplete(() -> System.out.println("\n流完成"))
            .doOnError(error -> System.err.println("流错误: " + error.getMessage()))
            .blockLast();
}
```

### SSE 流式输出（WebFlux Controller 示例）

```java
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/ai")
public class AIController {

    private final LightAIClient client;

    public AIController(LightAIClient client) {
        this.client = client;
    }

    /**
     * SSE 流式对话接口
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(@RequestBody String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chatStream(request)
                .filter(chunk -> chunk.getChoices() != null && !chunk.getChoices().isEmpty())
                .map(chunk -> chunk.getChoices().get(0).getDelta().getContent())
                .filter(content -> content != null && !content.isEmpty());
    }

    /**
     * 带格式的 SSE 流式对话（前端更易处理）
     */
    @PostMapping(value = "/chat/stream-formatted", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<Map<String, Object>> streamChatFormatted(@RequestBody String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chatStream(request)
                .map(chunk -> {
                    Map<String, Object> result = new HashMap<>();
                    
                    if (chunk.isDoneChunk()) {
                        result.put("type", "done");
                        result.put("usage", chunk.getUsage());
                    } else if (chunk.isReasoningChunk()) {
                        result.put("type", "reasoning");
                        result.put("content", chunk.getReasoningContent());
                    } else if (chunk.getChoices() != null && !chunk.getChoices().isEmpty()) {
                        result.put("type", "content");
                        result.put("content", chunk.getChoices().get(0).getDelta().getContent());
                    }
                    
                    return result;
                });
    }
}
```

---

## Provider 管理

### 检查 Provider 可用性

```java
@Autowired
private LightAIClient client;

// 检查单个 Provider
boolean available = client.isProviderAvailable("openai");

// 获取所有可用的 Provider
List<String> providers = client.getAvailableProviders();
```

### 动态 Provider 管理

`DynamicProviderManager` 支持在运行时热更新 Provider 配置，无需重启应用。

```java
import cn.lightr.ai.core.provider.DynamicProviderManager;
import cn.lightr.ai.core.provider.ProviderRegistry;
import cn.lightr.ai.core.config.ProviderConfig;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ProviderAdminService {

    private final DynamicProviderManager providerManager;
    private final ProviderRegistry providerRegistry;

    public ProviderAdminService(DynamicProviderManager providerManager, 
                                 ProviderRegistry providerRegistry) {
        this.providerManager = providerManager;
        this.providerRegistry = providerRegistry;
    }

    /**
     * 重新加载所有 Provider 配置（增量更新，仅变更项生效）
     */
    public void refreshAll() {
        providerManager.refresh();
    }

    /**
     * 刷新单个 Provider（适用于 apiKey 轮换、模型切换等场景）
     */
    public void refreshOne(String providerId) {
        providerManager.refreshProvider(providerId);
    }

    /**
     * 查看当前已加载的配置源
     */
    public List<String> getConfigSources() {
        return providerManager.getConfigSourceNames();
    }

    /**
     * 获取所有 Provider 配置
     */
    public List<ProviderConfig> getAllProviders() {
        return providerRegistry.getAll();
    }

    /**
     * 获取启用的 Provider 配置
     */
    public List<ProviderConfig> getEnabledProviders() {
        return providerRegistry.getAllEnabled();
    }

    /**
     * 根据 ID 或别名获取 Provider 配置
     */
    public Optional<ProviderConfig> getProvider(String idOrAlias) {
        return providerRegistry.get(idOrAlias);
    }

    /**
     * 检查 Provider 是否存在
     */
    public boolean hasProvider(String idOrAlias) {
        return providerRegistry.has(idOrAlias);
    }

    /**
     * 获取所有别名映射
     */
    public void printAliases() {
        providerRegistry.getAllAliases().forEach((alias, providerId) -> {
            System.out.println(alias + " -> " + providerId);
        });
    }
}
```

### 运行时添加新 Provider

```java
import cn.lightr.ai.core.provider.ProviderFactory;
import cn.lightr.ai.core.config.ProviderConfig;

@Service
public class DynamicProviderService {

    private final ProviderFactory providerFactory;
    private final ProviderRegistry providerRegistry;

    public DynamicProviderService(ProviderFactory providerFactory,
                                   ProviderRegistry providerRegistry) {
        this.providerFactory = providerFactory;
        this.providerRegistry = providerRegistry;
    }

    /**
     * 动态添加新的 Provider
     */
    public void addProvider(ProviderConfig config) {
        // 验证配置
        if (!config.isValid()) {
            throw new IllegalArgumentException("Provider 配置无效");
        }

        // 检查是否已存在
        if (providerRegistry.has(config.getId())) {
            throw new IllegalStateException("Provider " + config.getId() + " 已存在");
        }

        // 初始化 Provider
        providerFactory.initializeProvider(config);
    }

    /**
     * 更新现有 Provider
     */
    public void updateProvider(String providerId, ProviderConfig newConfig) {
        if (!providerRegistry.has(providerId)) {
            throw new IllegalStateException("Provider " + providerId + " 不存在");
        }

        // 重新加载 Provider（会先移除再初始化）
        providerFactory.reloadProvider(newConfig);
    }

    /**
     * 移除 Provider
     */
    public void removeProvider(String providerId) {
        providerFactory.removeProvider(providerId);
    }

    /**
     * 创建 Provider 配置示例
     */
    public ProviderConfig createExampleConfig() {
        return ProviderConfig.builder()
                .id("custom-gpt4")
                .type("openai")
                .name("自定义 GPT-4")
                .baseUrl("https://api.openai.com/v1")
                .apiKey("sk-xxxxxxxx")
                .model("gpt-4o")
                .enabled(true)
                .engineType("spring-ai")
                .maxRetries(3)
                .build();
    }
}
```

### 典型使用场景

**API Key 轮换：** 在 `ai-providers.json` 或 YAML 中更新 `apiKey` 后，调用 `refreshProvider("openai")` 即可生效，无需重启。

**动态新增 Provider：** 在配置文件中添加新 Provider 条目后，调用 `refresh()` 即可加载，同时已有 Provider 不受影响。

**禁用/启用 Provider：** 将 `enabled` 改为 `false` 后调用 `refresh()`，该 Provider 将被自动移除。

---

## 工具调用

### 定义工具

使用 `ToolDefinition` 和 `FunctionDefinition` 构建符合 OpenAI 格式的工具描述：

```java
import cn.lightr.ai.core.tool.ToolDefinition;
import cn.lightr.ai.core.tool.FunctionDefinition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 构建参数 Schema（JSON Schema 格式）
Map<String, Object> properties = new HashMap<>();
properties.put("city", Map.of(
        "type", "string",
        "description", "城市名称，如：北京、上海"
));
properties.put("unit", Map.of(
        "type", "string",
        "enum", List.of("celsius", "fahrenheit"),
        "description", "温度单位"
));

Map<String, Object> parameters = new HashMap<>();
parameters.put("type", "object");
parameters.put("properties", properties);
parameters.put("required", List.of("city"));

ToolDefinition weatherTool = ToolDefinition.builder()
        .type("function")
        .function(FunctionDefinition.builder()
                .name("get_weather")
                .description("查询指定城市的当前天气")
                .parameters(parameters)
                .strict(false)
                .build())
        .build();
```

### 发起工具调用请求

```java
ChatRequest request = ChatRequest.builder()
        .providerId("openai")
        .messages(List.of(ReqMessage.user("北京今天天气怎么样？")))
        .tools(List.of(weatherTool))
        .build();

client.chat(request)
        .doOnNext(response -> {
            var choice = response.getChoices().get(0);
            var message = choice.getMessage();

            // 检查是否需要调用工具
            if ("tool_calls".equals(choice.getFinishReason()) && message.getToolCalls() != null) {
                message.getToolCalls().forEach(toolCall -> {
                    String toolName = toolCall.getFunction().getName();
                    String arguments = toolCall.getFunction().getArguments();
                    System.out.println("调用工具: " + toolName + ", 参数: " + arguments);
                    // 在此执行实际工具逻辑，然后将结果回传到下一轮对话
                });
            } else {
                System.out.println("直接回答: " + message.getContent());
            }
        })
        .block();
```

---

## 中间件配置

### 日志中间件

```yaml
lightr:
  ai:
    logging:
      enabled: true               # 是否启用日志中间件（默认 true）
      log-request-details: true   # 打印请求详情
      log-response-details: true  # 打印响应详情
      max-content-length: 500     # 内容截断长度
```

### 重试中间件

```yaml
lightr:
  ai:
    retry:
      enabled: true                   # 是否启用重试（默认 true）
      max-attempts: 3                 # 最大重试次数
      initial-backoff-seconds: 2      # 初始退避时间（秒）
      max-backoff-seconds: 10         # 最大退避时间（秒）
      only-retry-transient: true      # 仅重试临时性错误（如 503）
      disable-spring-ai-retry: true   # 禁用 Spring AI 内置重试
```

### 自定义中间件

中间件按优先级数字从小到大执行（数字越小越靠外层）。

**系统保留优先级：1 ~ 99，用户自定义从 100 开始。**

| 优先级 | 内置中间件 |
|---|---|
| 1 | `RequestLoggerMiddleware` |
| 2 | `RetryBoundaryMiddleware` |
| 10 | `RetryMiddleware` |
| 11 | `UnifiedLoggingMiddleware` |
| 100+ | 用户自定义 |

#### 普通请求中间件

```java
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.middleware.Middleware;
import cn.lightr.ai.core.middleware.MiddlewareChain;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class AuthMiddleware implements Middleware<ChatMessage> {

    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        String providerId = context.getProviderConfig().getId();

        // 前置处理：请求前执行（如鉴权、参数注入）
        System.out.println("请求前 - Provider: " + providerId);

        return next.execute(context)
                .doOnNext(response -> {
                    // 后置处理：响应后执行（如结果加工、指标统计）
                    System.out.println("请求后 - 响应成功");
                })
                .doOnError(error -> {
                    // 错误处理
                    System.err.println("请求失败: " + error.getMessage());
                });
    }

    @Override
    public int getPriority() {
        return 100; // 用户自定义优先级，100+
    }
}
```

#### 流式请求中间件

```java
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.MiddlewareContext;
import cn.lightr.ai.core.middleware.StreamMiddleware;
import cn.lightr.ai.core.middleware.StreamMiddlewareChain;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

@Component
public class MetricsStreamMiddleware implements StreamMiddleware {

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        long startTime = System.currentTimeMillis();

        return next.execute(context)
                .doOnComplete(() -> {
                    long duration = System.currentTimeMillis() - startTime;
                    System.out.println("流式请求完成，耗时: " + duration + "ms");
                })
                .doOnError(error ->
                    System.err.println("流式请求失败: " + error.getMessage())
                );
    }

    @Override
    public int getPriority() {
        return 110;
    }
}
```

---

## 请求日志持久化（AIRequestLogger）

启用后可将完整的请求/响应数据存库或推送到监控系统。

### 第一步：开启配置

```yaml
lightr:
  ai:
    request-logger:
      enabled: true
```

### 第二步：实现接口

**简化版（推荐）：** 实现 `AIRequestLogger.Simple`，同时处理流式和非流式请求。

```java
import cn.lightr.ai.core.logger.AIRequestLogger;
import org.springframework.stereotype.Component;

@Component
public class MyRequestLogger implements AIRequestLogger.Simple {

    @Override
    public void log(AIRequestLogger.UnifiedRequestLog log) {
        System.out.printf("[%s] provider=%s model=%s duration=%dms success=%b content=%s%n",
                log.isStream() ? "STREAM" : "CHAT",
                log.getProviderId(),
                log.getModel(),
                log.getDuration(),
                log.isSuccess(),
                log.getFullContent()
        );

        if (!log.isSuccess()) {
            System.err.println("Error: " + log.getErrorMessage());
        }
    }
}
```

**完整版：** 实现 `AIRequestLogger`，分别处理普通和流式请求。

```java
@Component
public class MyFullLogger implements AIRequestLogger {

    @Override
    public void logChatRequest(ChatRequestLog log) {
        // 处理普通对话日志
        // log.getProviderId(), log.getModel(), log.getDuration(), ...
    }

    @Override
    public void logStreamRequest(StreamRequestLog log) {
        // 处理流式对话日志
        // log.getFullContent(), log.getFullReasoning(), log.getTotalChunks(), ...
    }
}
```

---

## 完整配置参考

```yaml
lightr:
  ai:
    # 是否启用 Light AI
    enabled: true

    # 配置源设置
    config:
      source: json                             # 配置源类型（json）
      file: classpath:ai-providers.json        # JSON 配置文件路径
      auto-init: true                          # 启动时自动初始化 Provider

    # 日志中间件
    logging:
      enabled: true
      log-request-details: true
      log-response-details: true
      max-content-length: 500

    # 重试中间件
    retry:
      enabled: true
      max-attempts: 3
      initial-backoff-seconds: 2
      max-backoff-seconds: 10
      only-retry-transient: true
      disable-spring-ai-retry: true

    # 请求日志记录器
    request-logger:
      enabled: false

    # Provider 配置（YAML 配置源，优先级高于 JSON 文件）
    providers:
      openai:
        id: openai
        type: openai
        name: OpenAI
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        enabled: true
        max-retries: 3
        engine-type: spring-ai
        stream: true
        functions: true
        vision: true
```

---

## 消息构建工具

### ReqMessage 静态工厂

```java
import cn.lightr.ai.core.message.ReqMessage;

// 用户消息
ReqMessage user = ReqMessage.user("你好，请介绍一下自己");

// 助手消息（多轮对话中保存历史）
ReqMessage assistant = ReqMessage.assistant("你好！我是一个 AI 助手...");

// 系统消息（也可通过 ChatRequest.systemPrompt 传入）
ReqMessage system = ReqMessage.system("你是一个专业的 Java 开发专家");

// 多轮对话示例
List<ReqMessage> history = List.of(
        ReqMessage.system("你是一个专业的 Java 开发专家"),
        ReqMessage.user("什么是 Spring Boot 自动配置？"),
        ReqMessage.assistant("Spring Boot 自动配置是..."),
        ReqMessage.user("能给个代码示例吗？")
);
```

### StreamChunk 辅助方法

```java
import cn.lightr.ai.core.message.StreamChunk;

client.chatStream(request)
        .doOnNext(chunk -> {
            if (chunk.isDoneChunk()) {
                // 流结束标志 [DONE]
                System.out.println("\n--- 流结束 ---");
            } else if (chunk.isReasoningChunk()) {
                // 推理内容块（deepseek-r1 / o1 等推理模型）
                System.out.print("[思考] " + chunk.getReasoningContent());
            } else if (chunk.isFirstChunk()) {
                // 第一个内容块（可用于计算首 Token 延迟）
                System.out.print("[首Token] " + chunk.getContent());
            } else {
                // 普通内容块
                System.out.print(chunk.getContent());
            }
        })
        .blockLast();
```

---

## 架构概览

```
用户代码
    |
    ▼
LightAIClient.chat() / chatStream()
    |
    ▼
MiddlewareChain（责任链）
    ├─ RequestLoggerMiddleware  (优先级 1)
    ├─ RetryBoundaryMiddleware  (优先级 2)
    ├─ RetryMiddleware          (优先级 10)
    ├─ UnifiedLoggingMiddleware (优先级 11)
    └─ 用户自定义中间件          (优先级 100+)
    |
    ▼
AIEngine.chat() / chatStream()
    ├─ SpringAIEngine  (适配 Spring AI ChatModel)
    └─ CustomAIEngine  (自定义引擎)
    |
    ▼
AI Provider API（OpenAI / 智谱AI / DeepSeek / Moonshot / Ollama 等）
```

---

## 更多示例

### 多 Provider 切换

```java
@Service
public class MultiProviderService {

    private final LightAIClient client;

    public MultiProviderService(LightAIClient client) {
        this.client = client;
    }

    /**
     * 根据场景选择不同的 Provider
     */
    public String chatWithProvider(String providerId, String message) {
        // 检查 Provider 是否可用
        if (!client.isProviderAvailable(providerId)) {
            // 降级到默认 Provider
            providerId = "openai";
        }

        ChatRequest request = ChatRequest.builder()
                .providerId(providerId)
                .messages(List.of(ReqMessage.user(message)))
                .build();

        return client.chat(request)
                .map(r -> r.getChoices().get(0).getMessage().getContent())
                .block();
    }

    /**
     * 智能路由：根据消息内容选择 Provider
     */
    public String smartRoute(String message) {
        String providerId;
        
        // 代码相关使用 GPT-4
        if (message.contains("代码") || message.contains("编程")) {
            providerId = "gpt4";
        }
        // 中文对话使用智谱
        else if (isChinese(message)) {
            providerId = "zhipu";
        }
        // 默认使用 OpenAI
        else {
            providerId = "openai";
        }

        return chatWithProvider(providerId, message);
    }

    private boolean isChinese(String text) {
        return text.chars().anyMatch(c -> c >= 0x4E00 && c <= 0x9FA5);
    }
}
```

### 带超时的对话

```java
/**
 * 带超时的对话
 */
public String chatWithTimeout(String message, Duration timeout) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(message)))
            .build();

    return client.chat(request)
            .map(r -> r.getChoices().get(0).getMessage().getContent())
            .timeout(timeout)
            .onErrorResume(TimeoutException.class, e -> {
                return Mono.just("请求超时，请稍后重试");
            })
            .block();
}
```

### 错误处理和重试

```java
/**
 * 带错误处理的对话
 */
public String chatWithErrorHandling(String message) {
    ChatRequest request = ChatRequest.builder()
            .providerId("openai")
            .messages(List.of(ReqMessage.user(message)))
            .build();

    return client.chat(request)
            .map(r -> r.getChoices().get(0).getMessage().getContent())
            .doOnError(error -> {
                System.err.println("AI 请求失败: " + error.getMessage());
            })
            .onErrorResume(error -> {
                // 返回降级响应
                return Mono.just("抱歉，服务暂时不可用，请稍后重试");
            })
            .block();
}
```
