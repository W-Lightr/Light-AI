# light-ai-core 快速入门

## 简介

`light-ai-core` 是 light-ai 框架的核心模块，提供统一的 AI 对话能力，支持多 Provider 管理、中间件扩展、流式响应、工具调用等功能。

**核心特性：**
- 统一客户端 `LightAIClient`，屏蔽底层 AI 引擎差异
- 多 Provider 管理，支持 OpenAI、智谱AI 及任意 OpenAI 兼容接口
- 流式响应支持，含推理内容（reasoning_content）提取
- 责任链中间件体系（日志、重试、限流、自定义）
- 两种配置源：YAML 内嵌配置 / JSON 文件配置
- 生产级 HTTP 客户端（Reactor Netty，连接池、超时、代理、HTTP/2）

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

    // 普通对话
    public String chat(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .temperature(0.7)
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

    // 多轮对话
    public String multiTurnChat(List<ReqMessage> history, String newMessage) {
        List<ReqMessage> messages = new java.util.ArrayList<>(history);
        messages.add(ReqMessage.user(newMessage));

        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(messages)
                .build();

        return client.chat(request)
                .map(msg -> msg.getChoices().get(0).getMessage().getContent())
                .block();
    }

    // 流式对话
    public Flux<String> chatStream(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .build();

        return client.chatStream(request)
                .filter(chunk -> chunk.getChoices() != null && !chunk.getChoices().isEmpty())
                .map(chunk -> {
                    String content = chunk.getChoices().get(0).getDelta().getContent();
                    return content != null ? content : "";
                })
                .filter(content -> !content.isEmpty());
    }

    // 流式对话（含推理内容，适用于 o1/o3/deepseek-r1 等推理模型）
    public Flux<String> chatStreamWithReasoning(String userMessage) {
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .thinking(true)
                .build();

        return client.chatStream(request)
                .map(chunk -> {
                    if (chunk.isReasoningChunk()) {
                        return "[思考] " + chunk.getReasoningContent();
                    }
                    if (chunk.isDoneChunk()) {
                        return "";
                    }
                    String content = chunk.getChoices() != null
                            ? chunk.getChoices().get(0).getDelta().getContent()
                            : "";
                    return content != null ? content : "";
                })
                .filter(s -> !s.isEmpty());
    }
}
```

---

## ChatRequest 参数说明

| 参数 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `providerId` | String | 必填 | Provider ID，与配置中的 id 对应 |
| `messages` | List\<ReqMessage\> | 必填 | 消息列表 |
| `systemPrompt` | String | null | 系统提示词 |
| `model` | String | null | 模型名称，为空时使用 Provider 默认模型 |
| `temperature` | Double | 0.7 | 温度参数（0.0 ~ 2.0） |
| `maxTokens` | Integer | 0 | 最大 Token 数，0 表示不限制 |
| `topP` | Double | null | Top-P 采样 |
| `tools` | List\<ToolDefinition\> | null | 工具列表（函数调用） |
| `thinking` | Boolean | null | 是否启用推理模式（o1/deepseek-r1） |
| `extraBody` | Map | null | 传递给模型 API 的额外请求体参数 |
| `extraArgs` | Map | null | 引擎自定义参数 |

---

## Provider 配置说明

### 核心参数

| 参数（YAML）| JSON 字段 | 类型 | 默认值 | 必填 | 说明 |
|---|---|---|---|---|---|
| `id` | `id` | String | — | ✅ | Provider 唯一标识，全局唯一 |
| `type` | `type` | String | — | ✅ | Provider 类型：`openai` / `zhipu` |
| `name` | `name` | String | — | — | 显示名称，仅用于标识 |
| `base-url` | `baseUrl` | String | — | ✅ | API 基础 URL |
| `completions-path` | `completionsPath` | String | null | — | 自定义补全接口后缀路径 |
| `api-key` | `apiKey` | String | — | ✅ | API 密钥 |
| `model` | `model` | String | — | ✅ | 默认模型名称 |
| `enabled` | `enabled` | Boolean | `true` | — | 是否启用该 Provider |
| `aliases` | `aliases` | List\<String\> | null | — | Provider 别名，可通过别名路由 |
| `engine-type` | `engineType` | String | `spring-ai` | — | 引擎类型：`spring-ai` / `custom` |
| `max-retries` | `maxRetries` | Integer | `3` | — | 最大重试次数 |
| `stream` | `stream` | Boolean | `true` | — | 是否支持流式响应 |
| `functions` | `functions` | Boolean | `true` | — | 是否支持函数调用（工具调用） |
| `vision` | `vision` | Boolean | `false` | — | 是否支持图片输入 |

### 请求参数透传

`extraArg` 和 `extraBody` 用于传递 Provider 级别的默认参数，会被 `ChatRequest` 中同名参数覆盖。

| 参数 | JSON 字段 | 说明 |
|---|---|---|
| `extra-arg` | `extraArg` | 传递给引擎的额外参数，如 `temperature`、`top_p`、`presence_penalty` 等 |
| `extra-body` | `extraBody` | 直接追加到模型 API 请求体中的额外字段 |
| `headers` | `headers` | 自定义 HTTP 请求头（MultiValueMap 格式） |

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
        # Provider 级别默认参数（可被 ChatRequest 覆盖）
        extra-arg:
          temperature: 0.7
          top_p: 1.0
          presence_penalty: 0.0
          frequency_penalty: 0.0
        # 直接追加到请求体
        extra-body:
          organization: org-xxxxxxxxx
        # 自定义请求头
        headers:
          X-Request-Source:
            - light-ai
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

### 自定义补全路径

部分私有化部署或兼容 API 的补全接口路径不是标准的 `/chat/completions`，可通过 `completionsPath` 自定义：

```yaml
lightr:
  ai:
    providers:
      custom-llm:
        id: custom-llm
        type: openai
        base-url: https://your-api.com
        completions-path: /v2/chat/completions   # 自定义后缀路径
        api-key: your-key
        model: your-model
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

### OpenAI 兼容接口（第三方/私有化部署）

只需将 `type` 设为 `openai`，修改 `base-url` 即可接入任意 OpenAI 兼容 API（DeepSeek、Moonshot、本地 Ollama 等）：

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
        engine-type: spring-ai

      moonshot:
        id: moonshot
        type: openai
        name: Moonshot
        base-url: https://api.moonshot.cn/v1
        api-key: ${MOONSHOT_API_KEY}
        model: moonshot-v1-8k
        engine-type: spring-ai

      ollama:
        id: ollama
        type: openai
        name: Ollama 本地
        base-url: http://localhost:11434/v1
        api-key: ollama          # 本地部署填任意非空值
        model: llama3
        engine-type: spring-ai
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

**JSON 文件等效配置：**

```json
{
  "providers": [
    {
      "id": "openai",
      "type": "openai",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "sk-xxxxxxxx",
      "model": "gpt-4o",
      "enabled": true,
      "engineType": "spring-ai",
      "maxRetries": 3,
      "stream": true,
      "functions": true,
      "vision": true,
      "aliases": ["gpt4", "chat-default"],
      "extraBody": {
        "organization": "org-xxxxxxxx"
      },
      "headers": {
        "X-Request-Source": ["light-ai"]
      },
      "proxy": {
        "host": "127.0.0.1",
        "port": 7890,
        "protocol": "http"
      },
      "httpClient": {
        "connectTimeout": 10000,
        "readTimeout": 180000,
        "writeTimeout": 30000,
        "responseTimeout": 300000,
        "maxConnections": 500,
        "maxConnectionsPerHost": 50,
        "keepAlive": true,
        "tcpNoDelay": true,
        "poolEnabled": true,
        "compress": true
      }
    }
  ]
}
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

## 检查 Provider 可用性

```java
@Autowired
private LightAIClient client;

// 检查单个 Provider
boolean available = client.isProviderAvailable("openai");

// 获取所有可用的 Provider
List<String> providers = client.getAvailableProviders();
```

---

## 工具调用（Function Calling）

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

## 自定义中间件

中间件按优先级数字从小到大执行（数字越小越靠外层）。

**系统保留优先级：1 ~ 99，用户自定义从 100 开始。**

| 优先级 | 内置中间件 |
|---|---|
| 1 | `RequestLoggerMiddleware` |
| 2 | `RetryBoundaryMiddleware` |
| 10 | `RetryMiddleware` |
| 11 | `UnifiedLoggingMiddleware` |
| 100+ | 用户自定义 |

### 普通请求中间件

实现 `Middleware<ChatMessage>` 接口，注册为 Spring Bean 即可自动生效：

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

        // context.putExtra("traceId", UUID.randomUUID().toString()); // 注入追踪 ID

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

### 流式请求中间件

实现 `StreamMiddleware` 接口处理流式场景：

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

### 同时处理普通和流式请求的中间件

```java
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.StreamChunk;
import cn.lightr.ai.core.middleware.*;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class TracingMiddleware implements Middleware<ChatMessage>, StreamMiddleware {

    @Override
    public Mono<ChatMessage> execute(MiddlewareContext context, MiddlewareChain<ChatMessage> next) {
        String traceId = generateTraceId();
        context.putExtra("traceId", traceId);
        return next.execute(context);
    }

    @Override
    public Flux<StreamChunk> execute(MiddlewareContext context, StreamMiddlewareChain next) {
        String traceId = generateTraceId();
        context.putExtra("traceId", traceId);
        return next.execute(context);
    }

    @Override
    public int getPriority() {
        return 100;
    }

    private String generateTraceId() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }
}
```

---

## 动态 Provider 管理

`DynamicProviderManager` 支持在运行时热更新 Provider 配置，无需重启应用。

### 刷新所有 Provider

```java
import cn.lightr.ai.core.provider.DynamicProviderManager;
import org.springframework.stereotype.Service;

@Service
public class ProviderAdminService {

    private final DynamicProviderManager providerManager;

    public ProviderAdminService(DynamicProviderManager providerManager) {
        this.providerManager = providerManager;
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
    public void printConfigSources() {
        providerManager.getConfigSourceNames().forEach(System.out::println);
    }
}
```

### 典型使用场景

**API Key 轮换：** 在 `ai-providers.json` 或 YAML 中更新 `apiKey` 后，调用 `refreshProvider("openai")` 即可生效，无需重启。

**动态新增 Provider：** 在配置文件中添加新 Provider 条目后，调用 `refresh()` 即可加载，同时已有 Provider 不受影响。

**禁用/启用 Provider：** 将 `enabled` 改为 `false` 后调用 `refresh()`，该 Provider 将被自动移除。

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
    │
    ▼
LightAIClient.chat() / chatStream()
    │
    ▼
MiddlewareChain（责任链）
    ├─ RequestLoggerMiddleware  (优先级 1)
    ├─ RetryBoundaryMiddleware  (优先级 2)
    ├─ RetryMiddleware          (优先级 10)
    ├─ UnifiedLoggingMiddleware (优先级 11)
    └─ 用户自定义中间件          (优先级 100+)
    │
    ▼
AIEngine.chat() / chatStream()
    ├─ SpringAIEngine  (适配 Spring AI ChatModel)
    └─ CustomAIEngine  (自定义引擎)
    │
    ▼
AI Provider API（OpenAI / 智谱AI / 兼容接口）
```
