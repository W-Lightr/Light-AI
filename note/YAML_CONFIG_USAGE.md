# YAML配置使用说明

## 概述

Light AI Starter 现在支持两种配置方式：
1. **YAML配置**（推荐）：直接在 `application.yml` 中配置
2. **JSON配置**：通过独立的 JSON 文件配置

YAML配置的优先级**高于**JSON配置（优先级：50 < 100，数字越小优先级越高）。

---

## 功能特性

### ✅ 已实现的功能

1. **扩展 LightAiProperties**
   - 添加了 `Map<String, ProviderProperties> providers` 字段
   - 新增 `ProviderProperties` 内部类支持完整的Provider配置

2. **创建 YamlConfigSource**
   - 实现 `ProviderConfigSource` 接口
   - 从 `lightr.ai.providers` 读取配置
   - 优先级设置为 50（高于JSON的100）

3. **扩展 ChatOptionsBuilder**
   - 添加 `buildZhiPuAiChatOptions()` 方法
   - 支持智谱AI的特有参数（requestId, doSample等）
   - 根据 `ChatModel` 类型自动选择对应的构建方法

4. **扩展 AIEngineFactory**
   - 启用 `createZhipuCompatibleModel()` 方法
   - 支持 `zhipu` 和 `zhipuai` 两种type值

5. **注册 YamlConfigSource Bean**
   - 在 `LightAiAutoConfiguration` 中自动注册
   - 无需额外配置即可使用

---

## 配置示例

### 1. YAML配置方式（推荐）

在 `application.yml` 中配置：

```yaml
lightr:
  ai:
    providers:
      # OpenAI官方
      openai-main:
        type: openai
        name: "OpenAI官方"
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        enabled: true
        engine-type: spring-ai
        extra-arg:
          temperature: 0.7
          maxTokens: 2000
      
      # 智谱AI
      zhipu-prod:
        type: zhipuai
        name: "智谱AI生产环境"
        base-url: https://open.bigmodel.cn/api/paas/v4
        api-key: ${ZHIPU_API_KEY}
        model: glm-4
        enabled: true
        engine-type: spring-ai
        extra-arg:
          temperature: 0.7
          maxTokens: 2000
          doSample: true
      
      # DeepSeek
      deepseek-main:
        type: deepseek
        name: "DeepSeek"
        base-url: https://api.deepseek.com/v1
        api-key: ${DEEPSEEK_API_KEY}
        model: deepseek-chat
        enabled: true
```

### 2. JSON配置方式

在 `ai-providers.json` 中配置：

```json
{
  "providers": [
    {
      "id": "openai-main",
      "type": "openai",
      "name": "OpenAI官方",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "${OPENAI_API_KEY}",
      "model": "gpt-4o",
      "enabled": true
    }
  ]
}
```

---

## 配置优先级

当同时存在YAML和JSON配置时：

```
YamlConfigSource (优先级50)
    ↓ 优先级更高
JsonConfigSource (优先级100)
```

**示例场景**：
- YAML中配置了 `openai-main` 和 `zhipu-prod`
- JSON中配置了 `openai-main` 和 `deepseek-main`
- 最终结果：使用YAML的 `openai-main`（覆盖JSON），保留 `zhipu-prod` 和 `deepseek-main`

---

## 支持的Provider类型

### 1. OpenAI及兼容API

```yaml
openai-main:
  type: openai  # 或 deepseek, moonshot
  base-url: https://api.openai.com/v1
  api-key: ${OPENAI_API_KEY}
  model: gpt-4o
  extra-arg:
    temperature: 0.7
    maxTokens: 2000
    topP: 0.9
    frequencyPenalty: 0.0
    presencePenalty: 0.0
```

### 2. 智谱AI

```yaml
zhipu-prod:
  type: zhipuai  # 或 zhipu
  base-url: https://open.bigmodel.cn/api/paas/v4
  api-key: ${ZHIPU_API_KEY}
  model: glm-4
  extra-arg:
    temperature: 0.7
    maxTokens: 2000
    topP: 0.9
    doSample: true
    requestId: "custom-request-id"
```

---

## 使用代码

```java
@Autowired
private LightAIClient aiClient;

public void chat() {
    // 使用YAML配置的Provider
    ChatRequest request = ChatRequest.builder()
        .message("你好")
        .build();
    
    // 使用openai-main
    ChatResponse response = aiClient.chat("openai-main", request);
    
    // 使用zhipu-prod
    ChatResponse response2 = aiClient.chat("zhipu-prod", request);
}
```

---

## 配置说明

### ProviderProperties 字段说明

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| type | String | ✅ | Provider类型（openai, zhipuai, deepseek等） |
| name | String | ❌ | 显示名称 |
| base-url | String | ✅ | API基础URL |
| completions-path | String | ❌ | 自定义completions路径 |
| api-key | String | ✅ | API密钥 |
| model | String | ✅ | 默认模型名称 |
| enabled | Boolean | ❌ | 是否启用（默认true） |
| engine-type | String | ❌ | 引擎类型（spring-ai或custom，默认spring-ai） |
| headers | Map | ❌ | 自定义请求头 |
| extra-arg | Map | ❌ | 额外配置参数（temperature等） |
| extra-body | Map | ❌ | 模型额外参数 |
| timeout | Integer | ❌ | 超时时间（毫秒，默认60000） |
| max-retries | Integer | ❌ | 最大重试次数（默认3） |
| stream | Boolean | ❌ | 是否支持流式（默认true） |

---

## 工作流程

```
1. Spring Boot 启动
   ↓
2. LightAiAutoConfiguration 初始化
   ↓
3. 创建 YamlConfigSource Bean（优先级50）
   创建 JsonConfigSource Bean（优先级100）
   ↓
4. DynamicProviderManager 扫描所有 ProviderConfigSource
   ↓
5. 按优先级排序（50 → 100）
   ↓
6. YamlConfigSource.loadConfigs()
   - 读取 lightr.ai.providers
   - 转换为 ProviderConfig
   ↓
7. JsonConfigSource.loadConfigs()
   - 读取 ai-providers.json
   - 转换为 ProviderConfig
   ↓
8. 合并配置（YAML覆盖JSON）
   ↓
9. ProviderFactory.initializeProviders()
   ↓
10. AIEngineFactory.createEngine()
    - 根据type选择对应的ChatModel
    - OpenAI → createOpenAiCompatibleModel()
    - ZhiPuAI → createZhipuCompatibleModel()
    ↓
11. SpringAIEngine(providerId, chatModel)
    ↓
12. 注册到 AIEngineRegistry
```

---

## 智谱AI特有参数

### ChatOptionsBuilder 支持的参数

```yaml
zhipu-prod:
  type: zhipuai
  extra-arg:
    # 通用参数
    temperature: 0.7      # 温度（0.0-1.0）
    maxTokens: 2000       # 最大Token数
    topP: 0.9            # Top P
    stop: ["停止词1"]    # 停止序列
    user: "user-id"       # 用户ID
    
    # 智谱AI特有参数
    requestId: "req-123"  # 请求ID
    doSample: true        # 是否采样
```

### AIEngineFactory 创建流程

```java
// 1. 检测到 type=zhipuai
if (providerType.equals("zhipuai")) {
    return createZhipuCompatibleModel(config);
}

// 2. 创建 ZhiPuAiApi
ZhiPuAiApi api = ZhiPuAiApi.builder()
    .apiKey(config.getApiKey())
    .baseUrl(config.getBaseUrl())
    .build();

// 3. 构建 ZhiPuAiChatOptions
ZhiPuAiChatOptions options = ZhiPuAiChatOptions.builder()
    .model(config.getModel())
    .temperature(0.7f)
    .maxTokens(2000)
    .topP(0.9f)
    .requestId("req-123")
    .doSample(true)
    .build();

// 4. 创建 ZhiPuAiChatModel
return new ZhiPuAiChatModel(api, options);
```

---

## 常见问题

### Q1: YAML和JSON配置能同时使用吗？

**答**：可以。YAML配置会覆盖JSON配置中相同ID的Provider，但保留JSON中YAML没有的Provider。

### Q2: 如何禁用JSON配置？

**答**：在 `application.yml` 中设置：

```yaml
lightr:
  ai:
    config:
      source: none  # 不使用JSON配置
```

或者删除/重命名 `ai-providers.json` 文件。

### Q3: 如何只使用JSON配置？

**答**：不在 `application.yml` 中配置 `lightr.ai.providers` 即可，系统会自动只使用JSON配置。

### Q4: 智谱AI的baseUrl是必填的吗？

**答**：在当前实现中是必填的。建议配置为：`https://open.bigmodel.cn/api/paas/v4`

### Q5: type可以使用zhipu还是zhipuai？

**答**：两者都支持：

```yaml
zhipu-prod:
  type: zhipu     # ✅ 支持
  # 或
  type: zhipuai   # ✅ 支持
```

---

## 测试建议

### 1. 验证YAML配置加载

启动应用时查看日志：

```
INFO  - Initializing YamlConfigSource
INFO  - 成功从YAML加载 4 个Provider配置
INFO  - Initializing JsonConfigSource with file: classpath:ai-providers.json
INFO  - 成功从JSON加载 2 个Provider配置
```

### 2. 验证Provider注册

```
INFO  - 创建AI引擎: type=spring-ai, provider=openai
INFO  - 创建AI引擎: type=spring-ai, provider=zhipuai
```

### 3. 测试对话功能

```java
@Test
public void testYamlConfig() {
    ChatRequest request = ChatRequest.builder()
        .message("你好，请介绍一下你自己")
        .build();
    
    // 测试OpenAI
    ChatResponse response1 = aiClient.chat("openai-main", request);
    assertNotNull(response1);
    
    // 测试智谱AI
    ChatResponse response2 = aiClient.chat("zhipu-prod", request);
    assertNotNull(response2);
}
```

---

## 下一步计划

- [ ] 添加更多AI平台支持（Anthropic、Gemini等）
- [ ] 支持动态刷新配置
- [ ] 添加配置验证和错误提示
- [ ] 支持配置加密
- [ ] 添加配置管理UI

---

## 相关文档

- [ChatModel初始化设计（Starter版）](./CHATMODEL_INITIALIZATION_DESIGN_STARTER.md)
- [依赖策略](./STARTER_DEPENDENCY_STRATEGY.md)
