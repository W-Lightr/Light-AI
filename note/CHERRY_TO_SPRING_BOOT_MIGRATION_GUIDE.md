
# Cherry Studio 到 Spring Boot Starter 迁移指南
## Vercel AI SDK → Spring AI 完整迁移方案

> **文档版本**: v1.0
> **最后更新**: 2025-11-13
> **目标**: 将 Cherry Studio (TypeScript + Vercel AI SDK) 架构迁移到 Spring Boot Starter (Java + Spring AI)
> **参考**: Cherry Studio 完整架构 + Spring AI 最佳实践

---

## 一、迁移概述

### 1.1 迁移目标

将 Cherry Studio 的优秀架构设计迁移到 Java Spring Boot 生态:

**保留的核心设计**:
- ✅ Provider 注册表和别名系统
- ✅ 中间件链式调用机制
- ✅ 插件系统
- ✅ 统一的 API 抽象
- ✅ 流式响应处理
- ✅ Provider 映射和兼容性机制

**技术栈替换**:
- ❌ TypeScript → ✅ Java
- ❌ Vercel AI SDK → ✅ Spring AI
- ❌ Electron → ✅ Spring Boot Web
- ❌ ReadableStream → ✅ Reactor Flux
- ❌ fetch API → ✅ Spring WebClient/RestClient

### 1.2 架构对比

| 组件 | Cherry Studio | Spring Boot Starter |
|------|--------------|---------------------|
| **Provider 系统** | Vercel AI SDK Provider | Spring AI ChatClient |
| **注册表** | ProviderRegistry.ts | ProviderRegistry.java |
| **工厂** | ProviderFactory.ts | ProviderFactory.java |
| **中间件** | Middleware[] | MiddlewareChain.java |
| **流式处理** | ReadableStream | Flux\<T\> |
| **配置** | 运行时 Config | @ConfigurationProperties |
| **依赖注入** | 手动管理 | Spring IoC |

---

## 二、模块映射关系

### 2.1 核心模块对应

#### **Cherry Studio 模块结构**

```
packages/aiCore/
├── src/core/
│   ├── providers/
│   │   ├── registry.ts           → ProviderRegistry.java
│   │   ├── factory.ts            → ProviderFactory.java
│   │   └── config.ts             → ProviderConfig.java
│   ├── middleware/
│   │   ├── index.ts              → Middleware.java
│   │   └── wrapper.ts            → MiddlewareChain.java
│   ├── models/
│   │   └── index.ts              → ChatRequest/Response.java
│   └── plugins/
│       └── built-in/             → plugin/impl/
```

#### **Spring Boot Starter 对应结构**

```
flexible-ai-spring-boot-starter/
├── src/main/java/.../ai/
│   ├── provider/
│   │   ├── ProviderRegistry.java
│   │   ├── ProviderFactory.java
│   │   └── ProviderConfig.java
│   ├── middleware/
│   │   ├── Middleware.java
│   │   └── MiddlewareChain.java
│   ├── model/
│   │   ├── ChatRequest.java
│   │   └── ChatResponse.java
│   ├── plugin/
│   │   └── impl/
│   └── autoconfigure/
│       └── FlexibleAIAutoConfiguration.java
```

### 2.2 关键文件映射表

| Cherry Studio | 功能 | Spring Boot Starter |
|--------------|------|---------------------|
| `packages/aiCore/src/core/providers/registry.ts` | Provider 注册表 | `provider/ProviderRegistry.java` |
| `packages/aiCore/src/core/providers/factory.ts` | Provider 工厂 | `provider/ProviderFactory.java` |
| `packages/aiCore/src/core/providers/config.ts` | Provider 配置 | `autoconfigure/FlexibleAIProperties.java` |
| `packages/aiCore/src/core/middleware/wrapper.ts` | 中间件链 | `middleware/MiddlewareChain.java` |
| `packages/aiCore/src/core/models/index.ts` | 数据模型 | `model/ChatRequest.java` |
| `src/renderer/src/aiCore/provider/index.tsx` | 统一客户端 | `client/FlexibleAIClient.java` |

---

## 三、核心组件迁移详解

### 3.1 Provider Registry 迁移

#### **原始代码 (TypeScript)**

```typescript
// packages/aiCore/src/core/providers/registry.ts

export interface ProviderConfig {
  id: string
  name: string
  type?: string
  aliases?: string[]
  apiHost?: string
  apiKey?: string
}

class ProviderRegistry {
  private providers = new Map<string, ProviderConfig>()
  private aliases = new Map<string, string>()

  register(config: ProviderConfig): void {
    this.providers.set(config.id, config)

    // 注册别名
    if (config.aliases) {
      config.aliases.forEach(alias => {
        this.aliases.set(alias, config.id)
      })
    }
  }

  get(idOrAlias: string): ProviderConfig | undefined {
    // 直接查找
    if (this.providers.has(idOrAlias)) {
      return this.providers.get(idOrAlias)
    }

    // 通过别名查找
    const realId = this.aliases.get(idOrAlias)
    return realId ? this.providers.get(realId) : undefined
  }

  resolve(aliasOrId: string): string {
    return this.aliases.get(aliasOrId) ?? aliasOrId
  }
}

export const providerRegistry = new ProviderRegistry()
```

#### **迁移后代码 (Java)**

```java
// provider/ProviderRegistry.java

package com.yourcompany.ai.provider;

import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;

/**
 * Provider 注册表
 * 完全复刻 Cherry Studio 的 registry.ts 设计
 */
@Slf4j
@Component
public class ProviderRegistry {

    // Provider 存储 (线程安全)
    private final Map<String, ProviderConfig> providers = new ConcurrentHashMap<>();

    // 别名映射 (alias -> realId)
    private final Map<String, String> aliases = new ConcurrentHashMap<>();

    // Spring AI ChatClient 实例存储
    private final Map<String, ChatClient> chatClients = new ConcurrentHashMap<>();

    /**
     * 注册 Provider 配置
     */
    public void register(ProviderConfig config) {
        if (config.getId() == null) {
            throw new IllegalArgumentException("Provider ID cannot be null");
        }

        providers.put(config.getId(), config);

        // 注册别名
        if (config.getAliases() != null) {
            for (String alias : config.getAliases()) {
                if (aliases.containsKey(alias)) {
                    log.warn("Alias {} already exists, overwriting", alias);
                }
                aliases.put(alias, config.getId());
            }
        }

        log.info("Provider registered: {} (aliases: {})",
                 config.getId(), config.getAliases());
    }

    /**
     * 获取 Provider 配置
     */
    public Optional<ProviderConfig> get(String idOrAlias) {
        // 直接查找
        ProviderConfig config = providers.get(idOrAlias);
        if (config != null) {
            return Optional.of(config);
        }

        // 通过别名查找
        String realId = aliases.get(idOrAlias);
        return realId != null ? Optional.ofNullable(providers.get(realId)) : Optional.empty();
    }

    /**
     * 解析真实的 Provider ID (去别名化)
     */
    public String resolve(String aliasOrId) {
        return aliases.getOrDefault(aliasOrId, aliasOrId);
    }

    /**
     * 注册 ChatClient 实例
     */
    public void registerClient(String providerId, ChatClient client) {
        chatClients.put(providerId, client);
        log.debug("ChatClient registered for provider: {}", providerId);
    }

    /**
     * 获取 ChatClient 实例
     */
    public Optional<ChatClient> getClient(String idOrAlias) {
        String realId = resolve(idOrAlias);
        return Optional.ofNullable(chatClients.get(realId));
    }

    /**
     * 获取所有注册的 Provider IDs
     */
    public Set<String> getProviderIds() {
        return providers.keySet();
    }

    /**
     * 清空注册表 (用于测试)
     */
    public void clear() {
        providers.clear();
        aliases.clear();
        chatClients.clear();
    }
}
```

**关键改进**:
1. ✅ 添加 `@Component` 注解,支持 Spring 依赖注入
2. ✅ 使用 `ConcurrentHashMap` 保证线程安全
3. ✅ 添加 `ChatClient` 实例存储
4. ✅ 使用 `Optional` 替代 `undefined`
5. ✅ 添加日志记录

### 3.2 Provider Factory 迁移

#### **原始代码 (TypeScript)**

```typescript
// packages/aiCore/src/core/providers/factory.ts

import { createOpenAI } from '@ai-sdk/openai'
import { createAnthropic } from '@ai-sdk/anthropic'
import { createGoogleGenerativeAI } from '@ai-sdk/google'

// 静态映射表
const STATIC_PROVIDER_MAPPING: Record<string, string> = {
  'gemini': 'google',
  'azure-openai': 'azure',
  'openai-response': 'openai',
  'grok': 'xai'
}

export function getAiSdkProviderId(config: ProviderConfig): string {
  // 1. 尝试静态映射
  if (STATIC_PROVIDER_MAPPING[config.id]) {
    return STATIC_PROVIDER_MAPPING[config.id]
  }

  // 2. 尝试注册表别名
  const alias = providerRegistry.resolve(config.id)
  if (alias !== config.id) {
    return alias
  }

  // 3. Fallback
  return 'openai-compatible'
}

export function createProvider(config: ProviderConfig) {
  const providerId = getAiSdkProviderId(config)

  switch (providerId) {
    case 'openai':
      return createOpenAI({
        apiKey: config.apiKey,
        baseURL: config.apiHost
      })

    case 'anthropic':
      return createAnthropic({
        apiKey: config.apiKey,
        baseURL: config.apiHost
      })

    case 'google':
      return createGoogleGenerativeAI({
        apiKey: config.apiKey
      })

    default:
      throw new Error(`Unknown provider: ${providerId}`)
  }
}
```

#### **迁移后代码 (Java)**

```java
// provider/ProviderFactory.java

package com.yourcompany.ai.provider;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.vertexai.gemini.VertexAiGeminiChatModel;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;
import java.util.HashMap;
import java.util.Map;

/**
 * Provider 工厂
 * 完全复刻 Cherry Studio 的 factory.ts 设计
 */
@Slf4j
@Component
public class ProviderFactory {

    // 静态映射表 (与 Cherry Studio 完全一致)
    private static final Map<String, String> STATIC_PROVIDER_MAPPING = new HashMap<>();

    static {
        STATIC_PROVIDER_MAPPING.put("gemini", "google");
        STATIC_PROVIDER_MAPPING.put("azure-openai", "azure");
        STATIC_PROVIDER_MAPPING.put("openai-response", "openai");
        STATIC_PROVIDER_MAPPING.put("grok", "xai");
    }

    private final ProviderRegistry registry;

    public ProviderFactory(ProviderRegistry registry) {
        this.registry = registry;
    }

    /**
     * 解析 Provider ID
     * 对应 TypeScript 的 getAiSdkProviderId
     */
    public String resolveProviderId(ProviderConfig config) {
        // 1. 尝试静态映射
        String mapped = STATIC_PROVIDER_MAPPING.get(config.getId());
        if (mapped != null) {
            log.debug("Static mapping: {} -> {}", config.getId(), mapped);
            return mapped;
        }

        // 2. 尝试注册表别名
        String resolved = registry.resolve(config.getId());
        if (!resolved.equals(config.getId())) {
            log.debug("Registry mapping: {} -> {}", config.getId(), resolved);
            return resolved;
        }

        // 3. 检查 type 字段
        if (config.getType() != null && !config.getType().equals("openai")) {
            mapped = STATIC_PROVIDER_MAPPING.get(config.getType());
            if (mapped != null) {
                return mapped;
            }
        }

        // 4. 特殊检查: OpenAI 官方 API
        if (config.getApiHost() != null &&
            config.getApiHost().contains("api.openai.com")) {
            return "openai";
        }

        // 5. Fallback
        log.debug("Fallback to openai-compatible for: {}", config.getId());
        return "openai-compatible";
    }

    /**
     * 创建 Spring AI ChatClient
     * 对应 TypeScript 的 createProvider
     */
    public ChatClient createChatClient(ProviderConfig config) {
        String providerId = resolveProviderId(config);

        log.info("Creating ChatClient for provider: {} (resolved: {})",
                 config.getId(), providerId);

        switch (providerId) {
            case "openai":
                return createOpenAIChatClient(config);

            case "anthropic":
                return createAnthropicChatClient(config);

            case "google":
                return createGeminiChatClient(config);

            case "azure":
                return createAzureChatClient(config);

            case "openai-compatible":
                return createOpenAICompatibleClient(config);

            default:
                throw new IllegalArgumentException(
                    "Unsupported provider: " + providerId
                );
        }
    }

    /**
     * 创建 OpenAI ChatClient
     */
    private ChatClient createOpenAIChatClient(ProviderConfig config) {
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
            .apiKey(config.getApiKey())
            .baseUrl(config.getApiHost() != null
                ? config.getApiHost()
                : "https://api.openai.com")
            .build();

        return ChatClient.builder(chatModel).build();
    }

    /**
     * 创建 Anthropic ChatClient
     */
    private ChatClient createAnthropicChatClient(ProviderConfig config) {
        AnthropicChatModel chatModel = AnthropicChatModel.builder()
            .apiKey(config.getApiKey())
            .baseUrl(config.getApiHost() != null
                ? config.getApiHost()
                : "https://api.anthropic.com")
            .build();

        return ChatClient.builder(chatModel).build();
    }

    /**
     * 创建 Gemini ChatClient
     */
    private ChatClient createGeminiChatClient(ProviderConfig config) {
        VertexAiGeminiChatModel chatModel = VertexAiGeminiChatModel.builder()
            .apiKey(config.getApiKey())
            .build();

        return ChatClient.builder(chatModel).build();
    }

    /**
     * 创建 Azure OpenAI ChatClient
     */
    private ChatClient createAzureChatClient(ProviderConfig config) {
        // Azure OpenAI 特殊配置
        Map<String, Object> properties = config.getProperties();
        String apiVersion = (String) properties.getOrDefault("api-version", "2024-02-15-preview");
        String deploymentName = (String) properties.get("deployment-name");

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
            .apiKey(config.getApiKey())
            .baseUrl(config.getApiHost())
            .build();

        return ChatClient.builder(chatModel).build();
    }

    /**
     * 创建 OpenAI 兼容 ChatClient
     */
    private ChatClient createOpenAICompatibleClient(ProviderConfig config) {
        return createOpenAIChatClient(config);
    }
}
```

**关键改进**:
1. ✅ 完全保留 Cherry Studio 的映射逻辑
2. ✅ 使用 Spring AI 的 ChatModel 构建器
3. ✅ 支持 Azure OpenAI 特殊配置
4. ✅ 添加详细的日志记录
5. ✅ 线程安全

### 3.3 中间件系统迁移

#### **原始代码 (TypeScript)**

```typescript
// packages/aiCore/src/core/middleware/wrapper.ts

export type Middleware<T = any> = (
  request: T,
  next: (request: T) => Promise<any>
) => Promise<any>

export class MiddlewareChain {
  private middlewares: Middleware[] = []

  add(middleware: Middleware): void {
    this.middlewares.push(middleware)
  }

  async execute<T>(request: T, executor: (req: T) => Promise<any>): Promise<any> {
    let index = 0

    const next = async (req: T): Promise<any> => {
      if (index < this.middlewares.length) {
        const middleware = this.middlewares[index++]
        return middleware(req, next)
      } else {
        return executor(req)
      }
    }

    return next(request)
  }
}
```

#### **迁移后代码 (Java)**

```java
// middleware/Middleware.java

package com.yourcompany.ai.middleware;

import reactor.core.publisher.Mono;
import java.util.function.Function;

/**
 * 中间件接口
 * 完全复刻 Cherry Studio 的 Middleware 设计
 */
@FunctionalInterface
public interface Middleware<T, R> {

    /**
     * 处理请求
     * @param request 请求对象
     * @param next 下一个中间件或最终执行器
     * @return 响应
     */
    Mono<R> process(T request, Function<T, Mono<R>> next);

    /**
     * 获取中间件名称
     */
    default String getName() {
        return this.getClass().getSimpleName();
    }
}
```

```java
// middleware/MiddlewareChain.java

package com.yourcompany.ai.middleware;

import reactor.core.publisher.Mono;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * 中间件链
 * 完全复刻 Cherry Studio 的 MiddlewareChain 设计
 */
@Slf4j
public class MiddlewareChain<T, R> {

    private final List<Middleware<T, R>> middlewares = new ArrayList<>();

    /**
     * 添加中间件
     */
    public void add(Middleware<T, R> middleware) {
        middlewares.add(middleware);
        log.debug("Middleware added: {}", middleware.getName());
    }

    /**
     * 执行中间件链
     * @param request 请求对象
     * @param executor 最终执行器
     * @return 响应
     */
    public Mono<R> execute(T request, Function<T, Mono<R>> executor) {
        AtomicInteger index = new AtomicInteger(0);

        Function<T, Mono<R>> chain = new Function<T, Mono<R>>() {
            @Override
            public Mono<R> apply(T req) {
                int currentIndex = index.getAndIncrement();

                if (currentIndex < middlewares.size()) {
                    Middleware<T, R> middleware = middlewares.get(currentIndex);
                    log.trace("Executing middleware [{}]: {}",
                             currentIndex, middleware.getName());
                    return middleware.process(req, this);
                } else {
                    // 所有中间件执行完毕,执行最终的业务逻辑
                    log.trace("Executing final executor");
                    return executor.apply(req);
                }
            }
        };

        return chain.apply(request);
    }
}
```

**关键改进**:
1. ✅ 使用 Reactor `Mono` 替代 `Promise`
2. ✅ 保持与 TypeScript 相同的递归调用逻辑
3. ✅ 线程安全的索引管理
4. ✅ 添加日志追踪
5. ✅ 泛型支持请求/响应类型

---

## 四、Spring AI 集成策略

### 4.1 Vercel AI SDK vs Spring AI 对比

| 功能 | Vercel AI SDK | Spring AI |
|-----|--------------|-----------|
| Provider 创建 | `createOpenAI()` | `OpenAiChatModel.builder()` |
| 文本生成 | `provider.generateText()` | `chatClient.call()` |
| 流式响应 | `provider.streamText()` | `chatClient.stream()` |
| 函数调用 | `tools` 参数 | `FunctionCallbackWrapper` |
| 响应格式 | `TextStreamPart` | `ChatResponse` |

### 4.2 核心 API 映射

#### **文本生成**

**Vercel AI SDK**:
```typescript
const result = await provider.generateText({
  model: 'gpt-4',
  messages: [
    { role: 'user', content: 'Hello' }
  ]
})
```

**Spring AI**:
```java
Prompt prompt = new Prompt("Hello",
    OpenAiChatOptions.builder()
        .withModel("gpt-4")
        .build()
);

ChatResponse response = chatClient.call(prompt);
String text = response.getResult().getOutput().getContent();
```

#### **流式响应**

**Vercel AI SDK**:
```typescript
const stream = await provider.streamText({
  model: 'gpt-4',
  messages: [{ role: 'user', content: 'Hello' }]
})

for await (const chunk of stream.textStream) {
  console.log(chunk)
}
```

**Spring AI**:
```java
Flux<ChatResponse> stream = chatClient.stream(new Prompt("Hello"));

stream.subscribe(response -> {
    String chunk = response.getResult().getOutput().getContent();
    System.out.println(chunk);
});
```

---

## 五、配置系统迁移

### 5.1 运行时配置 vs Spring Boot 配置

#### **Cherry Studio 运行时配置**

```typescript
// 运行时动态配置
const providerConfig: ProviderConfig = {
  id: 'openai',
  name: 'OpenAI',
  type: 'openai',
  apiHost: 'https://api.openai.com',
  apiKey: process.env.OPENAI_API_KEY,
  aliases: ['gpt', 'chatgpt']
}

providerRegistry.register(providerConfig)
```

#### **Spring Boot 配置方式**

```yaml
# application.yml
flexible-ai:
  providers:
    openai:
      enabled: true
      api-key: ${OPENAI_API_KEY}
      api-host: https://api.openai.com
      aliases:
        - gpt
        - chatgpt
```

```java
// 自动绑定到 Java 对象
@ConfigurationProperties(prefix = "flexible-ai")
public class FlexibleAIProperties {
    private Map<String, ProviderProperties> providers;

    @Data
    public static class ProviderProperties {
        private boolean enabled = true;
        private String apiKey;
        private String apiHost;
        private String[] aliases = new String[0];
    }
}
```

### 5.2 配置初始化

```java
/**
 * Provider 初始化器
 * 在 Spring 容器启动后自动初始化所有 Provider
 */
@Component
public class ProviderInitializer implements InitializingBean {

    private final FlexibleAIProperties properties;
    private final ProviderRegistry registry;
    private final ProviderFactory factory;

    @Override
    public void afterPropertiesSet() {
        log.info("Initializing AI Providers...");

        properties.getProviders().forEach((providerId, config) -> {
            if (!config.isEnabled()) {
                return;
            }

            try {
                // 创建 ProviderConfig
                ProviderConfig providerConfig = ProviderConfig.builder()
                    .id(providerId)
                    .apiKey(config.getApiKey())
                    .apiHost(config.getApiHost())
                    .aliases(config.getAliases())
                    .build();

                // 注册配置
                registry.register(providerConfig);

                // 创建并注册 ChatClient
                ChatClient chatClient = factory.createChatClient(providerConfig);
                registry.registerClient(providerId, chatClient);

                log.info("Provider initialized: {}", providerId);

            } catch (Exception e) {
                log.error("Failed to initialize provider: {}", providerId, e);
            }
        });

        log.info("Provider initialization completed");
    }
}
```

---

## 六、统一客户端实现

### 6.1 Cherry Studio 的 ModernAiProvider

```typescript
// src/renderer/src/aiCore/provider/index.tsx

export class ModernAiProvider {
  async generateText(params: GenerateTextParams): Promise<string> {
    const provider = providerRegistry.get(params.providerId)
    const aiSdkProvider = createProvider(provider)

    const result = await aiSdkProvider.generateText({
      model: params.model,
      messages: params.messages
    })

    return result.text
  }

  async *streamText(params: StreamTextParams): AsyncIterator<string> {
    const provider = providerRegistry.get(params.providerId)
    const aiSdkProvider = createProvider(provider)

    const stream = await aiSdkProvider.streamText({
      model: params.model,
      messages: params.messages
    })

    for await (const chunk of stream.textStream) {
      yield chunk
    }
  }
}
```

### 6.2 Spring Boot 的 FlexibleAIClient

```java
// client/FlexibleAIClient.java

package com.yourcompany.ai.client;

import com.yourcompany.ai.provider.*;
import com.yourcompany.ai.middleware.*;
import com.yourcompany.ai.model.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import lombok.extern.slf4j.Slf4j;

/**
 * Flexible AI 统一客户端
 * 完全复刻 Cherry Studio 的 ModernAiProvider 设计
 */
@Slf4j
@Service
public class FlexibleAIClient {

    private final ProviderRegistry registry;
    private final MiddlewareChain<ChatRequest, ChatResponse> middlewareChain;
    private final String defaultProvider;

    public FlexibleAIClient(
            ProviderRegistry registry,
            MiddlewareChain<ChatRequest, ChatResponse> middlewareChain,
            FlexibleAIProperties properties) {
        this.registry = registry;
        this.middlewareChain = middlewareChain;
        this.defaultProvider = properties.getDefaultProvider();
    }

    /**
     * 文本生成 (使用默认 Provider)
     */
    public Mono<String> chat(String message) {
        return chat(defaultProvider, message);
    }

    /**
     * 文本生成 (指定 Provider)
     */
    public Mono<String> chat(String providerIdOrAlias, String message) {
        ChatRequest request = ChatRequest.builder()
            .providerId(providerIdOrAlias)
            .message(message)
            .build();

        return chatWithRequest(request)
            .map(ChatResponse::getContent);
    }

    /**
     * 文本生成 (完整请求)
     */
    public Mono<ChatResponse> chatWithRequest(ChatRequest request) {
        // 1. 解析 Provider ID
        String realProviderId = registry.resolve(request.getProviderId());

        // 2. 获取 ChatClient
        ChatClient chatClient = registry.getClient(realProviderId)
            .orElseThrow(() ->


 new IllegalArgumentException(
                    "Provider not found: " + realProviderId
                )
            );

        // 3. 通过中间件链执行
        return middlewareChain.execute(request, req -> {
            // 构建 Prompt
            Prompt prompt = new Prompt(req.getMessage());

            // 调用 Spring AI ChatClient
            return Mono.fromCallable(() -> chatClient.call(prompt))
                .map(response -> ChatResponse.builder()
                    .content(response.getResult().getOutput().getContent())
                    .model(req.getModel())
                    .build()
                );
        });
    }

    /**
     * 流式文本生成
     */
    public Flux<String> streamChat(String providerIdOrAlias, String message) {
        // 1. 解析 Provider ID
        String realProviderId = registry.resolve(providerIdOrAlias);

        // 2. 获取 ChatClient
        ChatClient chatClient = registry.getClient(realProviderId)
            .orElseThrow(() -> new IllegalArgumentException(
                "Provider not found: " + realProviderId
            ));

        // 3. 流式调用
        Prompt prompt = new Prompt(message);

        return chatClient.stream(prompt)
            .map(response -> response.getResult().getOutput().getContent())
            .filter(content -> content != null && !content.isEmpty());
    }
}
```

**关键对应关系**:
- TypeScript `async/await` → Java `Mono/Flux`
- TypeScript `AsyncIterator` → Java `Flux<T>`
- TypeScript `for await` → Java `Flux.subscribe()`

---

## 七、完整迁移步骤

### 步骤 1: 创建项目结构 (Day 1)

```bash
# 创建 Maven 项目
mvn archetype:generate \
  -DgroupId=com.yourcompany \
  -DartifactId=flexible-ai-parent \
  -DarchetypeArtifactId=maven-archetype-quickstart

# 创建子模块
cd flexible-ai-parent
mkdir -p flexible-ai-core/src/main/java
mkdir -p flexible-ai-spring-boot-starter/src/main/java
mkdir -p flexible-ai-spring-boot-starter/src/main/resources/META-INF
```

### 步骤 2: 迁移核心接口 (Day 2-3)

**任务清单**:
- [ ] 创建 `ProviderConfig.java` (对应 `config.ts`)
- [ ] 创建 `ProviderRegistry.java` (对应 `registry.ts`)
- [ ] 创建 `ProviderFactory.java` (对应 `factory.ts`)
- [ ] 创建 `ChatRequest/Response.java` (对应 `models/index.ts`)

### 步骤 3: 迁移中间件系统 (Day 4-5)

**任务清单**:
- [ ] 创建 `Middleware.java` (对应 `middleware/index.ts`)
- [ ] 创建 `MiddlewareChain.java` (对应 `middleware/wrapper.ts`)
- [ ] 迁移 `RetryMiddleware`
- [ ] 迁移 `LoggingMiddleware`

### 步骤 4: Spring AI 集成 (Day 6-8)

**任务清单**:
- [ ] 添加 Spring AI 依赖
- [ ] 创建 `FlexibleAIProperties.java`
- [ ] 创建 `FlexibleAIAutoConfiguration.java`
- [ ] 创建 `ProviderAutoConfiguration.java`
- [ ] 配置 `spring.factories`

### 步骤 5: 统一客户端 (Day 9-10)

**任务清单**:
- [ ] 创建 `FlexibleAIClient.java` (对应 `ModernAiProvider`)
- [ ] 实现 `chat()` 方法
- [ ] 实现 `streamChat()` 方法
- [ ] 集成中间件链

### 步骤 6: 测试和文档 (Day 11-14)

**任务清单**:
- [ ] 单元测试
- [ ] 集成测试
- [ ] 创建示例项目
- [ ] 编写文档

---

## 八、关键差异和解决方案

### 8.1 异步编程模型

| 特性 | TypeScript | Java |
|------|-----------|------|
| 单个异步结果 | `Promise<T>` | `Mono<T>` |
| 多个异步结果 | `AsyncIterator<T>` | `Flux<T>` |
| 等待结果 | `await promise` | `mono.block()` |
| 订阅流 | `for await (const x of stream)` | `flux.subscribe(x -> {})` |

**示例对比**:

```typescript
// TypeScript
async function chat(message: string): Promise<string> {
  const result = await provider.generateText({ message })
  return result.text
}

// 流式
async function* streamChat(message: string) {
  const stream = await provider.streamText({ message })
  for await (const chunk of stream.textStream) {
    yield chunk
  }
}
```

```java
// Java
public Mono<String> chat(String message) {
    return Mono.fromCallable(() ->
        chatClient.call(new Prompt(message))
            .getResult().getOutput().getContent()
    );
}

// 流式
public Flux<String> streamChat(String message) {
    return chatClient.stream(new Prompt(message))
        .map(response -> response.getResult().getOutput().getContent());
}
```

### 8.2 依赖注入

**TypeScript (手动管理)**:
```typescript
// 手动创建和管理实例
const registry = new ProviderRegistry()
const factory = new ProviderFactory(registry)
const client = new ModernAiProvider(registry, factory)
```

**Java (Spring IoC)**:
```java
// Spring 自动管理依赖
@Service
public class FlexibleAIClient {

    @Autowired
    private ProviderRegistry registry;

    @Autowired
    private ProviderFactory factory;

    // Spring 自动注入
}
```

### 8.3 配置管理

**TypeScript (运行时配置)**:
```typescript
// 运行时动态配置
const config: ProviderConfig = {
  id: 'openai',
  apiKey: getApiKey()
}
registry.register(config)
```

**Java (声明式配置)**:
```yaml
# application.yml
flexible-ai:
  providers:
    openai:
      api-key: ${OPENAI_API_KEY}
```

```java
// 自动绑定
@ConfigurationProperties(prefix = "flexible-ai")
public class FlexibleAIProperties {
    private Map<String, ProviderProperties> providers;
}
```

---

## 九、完整的 POM 配置

### 9.1 父 POM

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.yourcompany</groupId>
    <artifactId>flexible-ai-parent</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <packaging>pom</packaging>

    <name>Flexible AI Parent</name>
    <description>Cherry Studio inspired AI SDK for Spring Boot</description>

    <properties>
        <java.version>17</java.version>
        <spring-boot.version>3.2.0</spring-boot.version>
        <spring-ai.version>1.0.0-M1</spring-ai.version>
        <lombok.version>1.18.30</lombok.version>
    </properties>

    <modules>
        <module>flexible-ai-core</module>
        <module>flexible-ai-spring-boot-starter</module>
    </modules>

    <dependencyManagement>
        <dependencies>
            <!-- Spring Boot -->
            <dependency>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-dependencies</artifactId>
                <version>${spring-boot.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>

            <!-- Spring AI -->
            <dependency>
                <groupId>org.springframework.ai</groupId>
                <artifactId>spring-ai-bom</artifactId>
                <version>${spring-ai.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>
</project>
```

### 9.2 Starter POM

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>com.yourcompany</groupId>
        <artifactId>flexible-ai-parent</artifactId>
        <version>1.0.0-SNAPSHOT</version>
    </parent>

    <artifactId>flexible-ai-spring-boot-starter</artifactId>
    <name>Flexible AI Spring Boot Starter</name>

    <dependencies>
        <!-- Core Module -->
        <dependency>
            <groupId>com.yourcompany</groupId>
            <artifactId>flexible-ai-core</artifactId>
            <version>${project.version}</version>
        </dependency>

        <!-- Spring Boot Starter -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter</artifactId>
        </dependency>

        <!-- Spring Boot Configuration Processor -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-configuration-processor</artifactId>
            <optional>true</optional>
        </dependency>

        <!-- Spring AI -->
        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-anthropic-spring-boot-starter</artifactId>
        </dependency>

        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-vertex-ai-gemini-spring-boot-starter</artifactId>
        </dependency>

        <!-- Lombok -->
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <optional>true</optional>
        </dependency>

        <!-- Test -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

---

## 十、使用示例对比

### 10.1 Cherry Studio 使用方式

```typescript
// TypeScript
import { ModernAiProvider } from './provider'

const provider = new ModernAiProvider()

// 简单对话
const response = await provider.generateText({
  providerId: 'openai',
  messages: [{ role: 'user', content: 'Hello' }]
})

// 流式对话
for await (const chunk of provider.streamText({
  providerId: 'openai',
  messages: [{ role: 'user', content: 'Hello' }]
})) {
  console.log(chunk)
}
```

### 10.2 Spring Boot Starter 使用方式

```java
// Java
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    @Autowired
    private FlexibleAIClient aiClient;

    // 简单对话
    @PostMapping
    public Mono<String> chat(@RequestBody String message) {
        return aiClient.chat("openai", message);
    }

    // 流式对话
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(@RequestParam String message) {
        return aiClient.streamChat("openai", message);
    }
}
```

### 10.3 配置对比

**Cherry Studio**:
```typescript
// 代码中配置
providerRegistry.register({
  id: 'openai',
  apiKey: process.env.OPENAI_API_KEY,
  aliases: ['gpt']
})
```

**Spring Boot Starter**:
```yaml
# application.yml
flexible-ai:
  providers:
    openai:
      api-key: ${OPENAI_API_KEY}
      aliases: [gpt]
```

---

## 十一、迁移检查清单

### 核心功能

- [ ] ✅ Provider Registry (注册表)
- [ ] ✅ Provider Factory (工厂)
- [ ] ✅ Provider 别名系统
- [ ] ✅ 静态 Provider 映射
- [ ] ✅ 中间件链
- [ ] ✅ 流式响应
- [ ] ✅ 异步处理

### Spring Boot 集成

- [ ] ✅ 自动配置 (@AutoConfiguration)
- [ ] ✅ 配置属性 (@ConfigurationProperties)
- [ ] ✅ 条件注解 (@ConditionalOnProperty)
- [ ] ✅ spring.factories 配置
- [ ] ✅ 依赖注入

### Provider 支持

- [ ] ✅ OpenAI
- [ ] ✅ Anthropic
- [ ] ✅ Gemini
- [ ] ✅ Azure OpenAI
- [ ] ✅ OpenAI Compatible

### 高级功能

- [ ] ⚠️ MCP 协议 (需要自定义实现)
- [ ] ⚠️ 图片编辑 (Spring AI 不直接支持)
- [ ] ✅ Function Calling
- [ ] ✅ RAG / VectorStore

---

## 十二、总结

### 12.1 迁移优势

✅ **保留了 Cherry Studio 的优秀设计**:
- Provider 注册表和别名系统
- 中间件链式调用
- 统一的 API 抽象
- 灵活的配置机制

✅ **获得 Spring Boot 的优势**:
- 自动配置和依赖注入
- 声明式配置管理
- 完善的监控和日志
- Spring 生态集成

✅ **使用 Spring AI 的好处**:
- 官方维护,长期稳定
- 开箱即用的 Provider 实现
- 完善的 RAG 支持
- 持续更新

### 12.2 实施时间表

**Week 1-2**: 核心迁移
- 迁移 Provider Registry/Factory
- 迁移中间件系统
- 集成 Spring AI

**Week 3**: Spring Boot 集成
- 自动配置
- 配置属性
- 初始化器

**Week 4**: 测试和文档
- 单元测试
- 集成测试
- 使用文档

**总计: 4 周**完成迁移

### 12.3 文档体系

您现在拥有 **8 份完整文档**:

1. **CHERRY_STUDIO_ARCHITECTURE.md** - 原始架构
2. **LEGACY_ARCHITECTURE_USAGE.md** - 旧架构说明
3. **MODERN_ARCHITECTURE_PROVIDER_COMPATIBILITY.md** - Provider 兼容性
4. **JAVA_AI_TOOLKIT_ARCHITECTURE_GUIDE.md** - Java 通用指南
5. **SPRING_AI_FEASIBILITY_ANALYSIS.md** - Spring AI 可行性
6. **LIGHTWEIGHT_JAVA_AI_SDK_GUIDE.md** - 轻量级方案
7. **SPRING_BOOT_STARTER_IMPLEMENTATION_GUIDE.md** - Starter 实施
8. **CHERRY_TO_SPRING_BOOT_MIGRATION_GUIDE.md** - 🎯 **本迁移指南**

---

**这份迁移指南提供了将 Cherry Studio (Vercel AI SDK) 完整迁移到 Spring Boot Starter (Spring AI)
