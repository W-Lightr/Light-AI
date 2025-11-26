
# ChatModel 初始化架构设计 - Spring Boot Starter 版本 v3

## 问题分析

### 问题 1：ChatOptionsBuilder 不支持不同的 ChatModel

当前 [`ChatOptionsBuilder`](src/main/java/cn/lightr/ai/core/engine/springai/ChatOptionsBuilder.java:26) 只支持 OpenAI：

```java
public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
    if (chatModel instanceof OpenAiChatModel) {
        return buildOpenAiChatOptions(request);
    }
    // todo 此处需要适配不同的ChatModel类型
    log.warn("未知的ChatModel类型: {}, 使用OpenAI兼容模式", chatModel.getClass().getName());
    return buildOpenAiChatOptions(request);
}
```

**需要添加对 ZhiPuAI、Anthropic 等其他平台的支持。**

### 问题 2：配置来源应该是 ProviderConfigSource

现有架构中，配置通过 [`ProviderConfigSource`](src/main/java/cn/lightr/ai/core/config/source/ProviderConfigSource.java:1) 加载：

```java
public interface ProviderConfigSource {
    List<ProviderConfig> loadConfigs();
    String getSourceName();
    int getPriority();
}
```

已有实现：
- [`JsonConfigSource`](src/main/java/cn/lightr/ai/core/config/source/JsonConfigSource.java:1)：从 JSON 文件加载

**需要新增 YamlConfigSource 实现，从 application.yml 加载配置。**

---

## 解决方案

### 方案 1：扩展 ChatOptionsBuilder 支持多平台

#### 1.1 添加 ZhiPuAI 支持

```java
package cn.lightr.ai.core.engine.springai;

import cn.lightr.ai.core.engine.EngineChatRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;

/**
 * ChatOptions构建器
 * 根据不同的ChatModel类型构建对应的ChatOptions
 * 支持运行时参数覆盖
 */
@Slf4j
public class ChatOptionsBuilder {
    
    /**
     * 根据ChatModel类型和请求参数构建ChatOptions
     */
    public ChatOptions buildChatOptions(ChatModel chatModel, EngineChatRequest request) {
        if (chatModel == null) {
            return null;
        }
        
        // 根据ChatModel的实际类型创建对应的ChatOptions
        if (chatModel instanceof OpenAiChatModel) {
            return buildOpenAiChatOptions(request);
        } else if (chatModel instanceof ZhiPuAiChatModel) {
            return buildZhiPuAiChatOptions(request);
        }
        // 可以继续添加其他平台...
        
        // 默认使用OpenAI兼容模式
        log.warn("未知的ChatModel类型: {}, 使用OpenAI兼容模式", 
            chatModel.getClass().getName());
        return buildOpenAiChatOptions(request);
    }
    
    /**
     * 构建OpenAI ChatOptions
     */
    private ChatOptions buildOpenAiChatOptions(EngineChatRequest request) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder();
        
        if (request.getModel() != null && !request.getModel().isEmpty()) {
            builder.model(request.getModel());
        }
        if (request.getTemperature() != null) {
            builder.temperature(request.getTemperature());
        }
        if (request.getMaxTokens() != null && request.getMaxTokens() != 0) {
            builder.maxCompletionTokens(request.getMaxTokens());
        }
        if (request.getTopP() != null) {
            builder.topP(request.getTopP());
        }
        if (request.getFrequencyPenalty() != null) {
            builder.frequencyPenalty(request.getFrequencyPenalty());
        }
        if (request.getPresencePenalty() != null) {
            builder.presencePenalty(request.getPresencePenalty());
        }
        if (request.getStop() != null && !request.getStop().isEmpty()) {
            builder.stop(request.getStop());
        }
        if (request.getUser() != null) {
            builder.user(request.getUser());
        }
        if (request.getExtraParams() != null && !request.getExtraParams().isEmpty()) {
            builder.extraBody(request.getExtraParams());
        }
        
        return builder.build();
    }
    
    /**
     * 构建ZhiPuAI ChatOptions
     */
    private ChatOptions buildZhiPuAiChatOptions(EngineChatRequest request) {
        ZhiPuAiChatOptions.Builder builder = ZhiPuAiChatOptions.builder();
        
        if (request.getModel() != null && !request.getModel().isEmpty()) {
            builder.withModel(request.getModel());
        }
        if (request.getTemperature() != null) {
            builder.withTemperature(request.getTemperature().floatValue());
        }
        if (request.getMaxTokens() != null && request.getMaxTokens() != 0) {
            builder.withMaxTokens(request.getMaxTokens());
        }
        if (request.getTopP() != null) {
            builder.withTopP(request.getTopP().floatValue());
        }
        
        return builder.build();
    }
}
```

---

### 方案 2：创建 YamlConfigSource 实现

#### 2.1 YamlConfigSource 类

```java
package cn.lightr.ai.core.config.source;

import cn.lightr.ai.autoconfigure.LightAiProperties;
import cn.lightr.ai.core.config.ProviderConfig;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * YAML配置源
 * 从application.yml中的lightr.ai.providers读取配置
 * 
 * 注意：这是 Starter 的实现，在 AutoConfiguration 中创建为 Bean
 */
@Slf4j
public class YamlConfigSource implements ProviderConfigSource {
    
    private final LightAiProperties properties;
    
    public YamlConfigSource(LightAiProperties properties) {
        this.properties = properties;
        log.info("YAML配置源初始化");
    }
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        List<ProviderConfig> configs = new ArrayList<>();
        
        // 从 LightAiProperties 中读取 providers 配置
        Map<String, LightAiProperties.ProviderProperties> providers = 
            properties.getProviders();
        
        if (providers == null || providers.isEmpty()) {
            log.debug("No providers configured in application.yml");
            return configs;
        }
        
        // 转换为 ProviderConfig
        providers.forEach((id, props) -> {
            try {
                ProviderConfig config = convertToProviderConfig(id, props);
                if (config.isValid()) {
                    configs.add(config);
                    log.debug("Loaded provider from YAML: {}", id);
                } else {
                    log.warn("Invalid provider configuration: {}", id);
                }
            } catch (Exception e) {
                log.error("Failed to load provider configuration: {}", id, e);
            }
        });
        
        log.info("成功从YAML加载 {} 个Provider配置", configs.size());
        return configs;
    }
    
    /**
     * 转换 ProviderProperties 为 ProviderConfig
     */
    private ProviderConfig convertToProviderConfig(
            String id, 
            LightAiProperties.ProviderProperties props) {
        
        return ProviderConfig.builder()
            .id(id)
            .type(props.getType())
            .name(props.getName() != null ? props.getName() : id)
            .baseUrl(props.getBaseUrl())
            .apiKey(props.getApiKey())
            .model(props.getModel())
            .enabled(props.getEnabled() != null ? props.getEnabled() : true)
            .timeout(props.getTimeout() != null ? props.getTimeout() : 60000)
            .maxRetries(props.getMaxRetries() != null ? props.getMaxRetries() : 3)
            .stream(props.getStream() != null ? props.getStream() : true)
            .functions(props.getFunctions() != null ? props.getFunctions() : true)
            .vision(props.getVision() != null ? props.getVision() : false)
            .engineType(props.getEngineType() != null ? props.getEngineType() : "spring-ai")
            .headers(props.getHeaders())
            .extraBody(props.getExtraBody())
            .build();
    }
    
    @Override
    public String getSourceName() {
        return "yaml-config";
    }
    
    @Override
    public int getPriority() {
        // YAML配置优先级高于JSON（数字越小优先级越高）
        return 50;
    }
}
```

#### 2.2 扩展 LightAiProperties

```java
package cn.lightr.ai.autoconfigure;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.MultiValueMap;

import java.util.Map;

/**
 * Light AI Starter 配置属性
 */
@Data
@ConfigurationProperties(prefix = "lightr.ai")
public class LightAiProperties {
    
    // ... 现有配置 ...
    
    /**
     * Provider 配置（从 application.yml 读取）
     */
    private Map<String, ProviderProperties> providers;
    
    /**
     * Provider 配置属性
     */
    @Data
    public static class ProviderProperties {
        /**
         * Provider 类型 (openai, zhipuai, anthropic 等)
         */
        private String type;
        
        /**
         * Provider 显示名称
         */
        private String name;
        
        /**
         * API 基础 URL
         */
        private String baseUrl;
        
        /**
         * API Key
         */
        private String apiKey;
        
        /**
         * 默认模型
         */
        private String model;
        
        /**
         * 是否启用
         */
        private Boolean enabled = true;
        
        /**
         * 超时时间(毫秒)
         */
        private Integer timeout = 60000;
        
        /**
         * 最大重试次数
         */
        private Integer maxRetries = 3;
        
        /**
         * 是否支持流式响应
         */
        private Boolean stream = true;
        
        /**
         * 是否支持函数调用
         */
        private Boolean functions = true;
        
        /**
         * 是否支持视觉(图片输入)
         */
        private Boolean vision = false;
        
        /**
         * 引擎类型
         */
        private String engineType = "spring-ai";
        
        /**
         * 自定义头部
         */
        private MultiValueMap<String, String> headers;
        
        /**
         * 额外配置参数
         */
        private Map<String, Object> extraBody;
    }
}
```

#### 2.3 在 LightAiAutoConfiguration 中注册 YamlConfigSource

```java
package cn.lightr.ai.autoconfigure;

// ... imports ...

@Slf4j
@AutoConfiguration
@ConditionalOnClass(LightAIClient.class)
@EnableConfigurationProperties(LightAiProperties.class)
public class LightAiAutoConfiguration {
    
    // ... 现有Bean配置 ...
    
    /**
     * 配置 YamlConfigSource
     * 从 application.yml 读取 Provider 配置
     */
    @Bean
    @ConditionalOnMissingBean(name = "yamlConfigSource")
    @ConditionalOnProperty(
        prefix = "lightr.ai", 
        name = "providers", 
        matchIfMissing = false
    )
    public YamlConfigSource yamlConfigSource(LightAiProperties properties) {
        log.info("Initializing YamlConfigSource");
        return new YamlConfigSource(properties);
    }
    
    // 保留现有的 JsonConfigSource Bean
    @Bean
    @ConditionalOnMissingBean(name = "jsonConfigSource")
    @ConditionalOnProperty(
        name = "lightr.ai.config.source", 
        havingValue = "json", 
        matchIfMissing = true
    )
    public JsonConfigSource jsonConfigSource(
            ObjectMapper objectMapper,
            ResourceLoader resourceLoader,
            LightAiProperties properties) {
        log.info("Initializing JsonConfigSource with file: {}", 
            properties.getConfig().getFile());
        return new JsonConfigSource(
            objectMapper, 
            resourceLoader, 
            properties.getConfig().getFile()
        );
    }
}
```

---

## 配置示例

### 方式 1：JSON 配置（现有方式）

```json
{
  "providers": [
    {
      "id": "openai-main",
      "type": "openai",
      "name": "OpenAI Main",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "sk-xxx",
      "model": "gpt-4o",
      "enabled": true,
      "engineType": "spring-ai"
    },
    {
      "id": "zhipu-prod",
      "type": "zhipuai",
      "name": "智谱AI",
      "baseUrl": "https://open.bigmodel.cn/api/paas/v4",
      "apiKey": "xxx.yyy",
      "model": "glm-4",
      "enabled": true,
      "engineType": "spring-ai"
    }
  ]
}
```

### 方式 2：YAML 配置（新增）

```yaml
lightr:
  ai:
    # Provider 配置（新增）
    providers:
      openai-main:                # providerId
        type: openai
        name: OpenAI Main
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        enabled: true
        timeout: 60000
        max-retries: 3
        stream: true
        functions: true
        vision: true
        engine-type: spring-ai
      
      openai-backup:              # 同平台多实例
        type: openai
        name: OpenAI Backup
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY_BACKUP}
        model: gpt-4o-mini
        enabled: true
        engine-type: spring-ai
      
      zhipu-prod:
        type: zhipuai
        name: 智谱AI
        base-url: https://open.bigmodel.cn/api/paas/v4
        api-key: ${ZHIPU_API_KEY}
        model: glm-4
        enabled: true
        engine-type: spring-ai
    
    # 原有配置保持不变
    config:
      source: json  # 如果设置为json，则从JSON文件加载
      file: classpath:ai-providers.json
```

---

## 工作流程

### 1. 配置加载顺序

```
DynamicProviderManager
  ↓
扫描所有 ProviderConfigSource Bean
  ↓
按优先级排序：
  - YamlConfigSource (priority=50)
  - JsonConfigSource (priority=100)
  ↓
加载配置并去重（相同 providerId 时优先级高的覆盖低的）
  ↓
ProviderFactory.initializeProviders()
  ↓
AIEngineFactory.createEngine()
  ↓
根据 ProviderConfig 创建对应的 ChatModel
  ↓
SpringAIEngine 使用 ChatModel 和 ChatOptionsBuilder
```

### 2. ChatModel 创建流程（在 AIEngineFactory 中）

```java
package cn.lightr.ai.core.engine;

import cn.lightr.ai.core.config.ProviderConfig;
import cn.lightr.ai.core.engine.springai.SpringAIEngine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiChatOptions;
import org.springframework.ai.zhipuai.api.ZhiPuAiApi;

@Slf4j
public class AIEngineFactory {
    
    public AIEngine createEngine(ProviderConfig config) {
        String engineType = config.getEngineType();
        
        if ("spring-ai".equalsIgnoreCase(engineType)) {
            return createSpringAIEngine(config);
        } else if ("custom".equalsIgnoreCase(engineType)) {
            return createCustomEngine(config);
        }
        
        throw new IllegalArgumentException("Unsupported engine type: " + engineType);
    }
    
    /**
     * 创建 Spring AI 引擎
     */
    private AIEngine createSpringAIEngine(ProviderConfig config) {
        ChatModel chatModel = createChatModel(config);
        return new SpringAIEngine(config.getId(), chatModel);
    }
    
    /**
     * 根据 type 创建对应的 ChatModel
     */
    private ChatModel createChatModel(ProviderConfig config) {
        String type = config.getType().toLowerCase();
        
        switch (type) {
            case "openai":
                return createOpenAiChatModel(config);
            case "zhipuai":
            case "zhipu":
                return createZhiPuAiChatModel(config);
            // 可以继续添加其他平台
            default:
                log.warn("Unknown provider type: {}, using OpenAI compatible mode", type);
                return createOpenAiChatModel(config);
        }
    }
    
    /**
     * 创建 OpenAI ChatModel
     */
    private ChatModel createOpenAiChatModel(ProviderConfig config) {
        log.info("Creating OpenAI ChatModel for provider: {}", config.getId());
        
        OpenAiApi openAiApi = new OpenAiApi(config.getBaseUrl(), config.getApiKey());
        
        OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
            .withModel(config.getModel())
            .build();
        
        return new OpenAiChatModel(openAiApi, defaultOptions);
    }
    
    /**
     * 创建 ZhiPuAI ChatModel
     */
    private ChatModel createZhiPuAiChatModel(ProviderConfig config) {
        log.info("Creating ZhiPuAI ChatModel for provider: {}", config.getId());
        
        ZhiPuAiApi zhipuApi = new ZhiPuAiApi(config.getBaseUrl(), config.getApiKey());
        
        ZhiPuAiChatOptions defaultOptions = ZhiPuAiChatOptions.builder()
            .withModel(config.getModel())
            .build();
        
        return new ZhiPuAiChatModel(zhipuApi, defaultOptions);
    }
    
    /**
     * 创建自定义引擎
     */
    private AIEngine createCustomEngine(ProviderConfig config) {
        return new CustomAIEngine(config);
    }
}
```

---

## 完整实现清单

### ✅ 需要修改的文件

#### 1. ChatOptionsBuilder（扩展多平台支持）
- **文件**：`src/main/java/cn/lightr/ai/core/engine/springai/ChatOptionsBuilder.java`
- **修改**：添加 `buildZhiPuAiChatOptions()` 方法
- **状态**：需要实现

#### 2. AIEngineFactory（添加 ChatModel 创建逻辑）
- **文件**：`src/main/java/cn/lightr/ai/core/engine/AIEngineFactory.java`
- **修改**：添加 `createChatModel()`, `createOpenAiChatModel()`, `createZhiPuAiChatModel()` 方法
- **状态**：需要实现

#### 3. LightAiProperties（扩展 providers 配置）
- **文件**：`src/main/java/cn/lightr/ai/autoconfigure/LightAiProperties.java`
- **修改**：添加 `Map<String, ProviderProperties> providers` 字段和 `ProviderProperties` 内部类
- **状态**：需要实现

#### 4. YamlConfigSource（新建）
- **文件**：`src/main/java/cn/lightr/ai/core/config/source/YamlConfigSource.java`
- **功能**：从 application.yml 读取 Provider 配置
- **状态**：需要创建

#### 5. LightAiAutoConfiguration（注册 YamlConfigSource Bean）
- **文件**：`src/main/java/cn/lightr/ai/autoconfigure/LightAiAutoConfiguration.java`
- **修改**：添加 `yamlConfigSource()` Bean 方法
- **状态**：需要实现

---

## 核心改进点总结

### 1. ✅ ChatOptionsBuilder 支持多平台
- OpenAI / OpenAI 兼容平台（DeepSeek、Moonshot 等）
- ZhiPuAI
- 可扩展到 Anthropic、Google Gemini 等

### 2. ✅ 配置来源符合现有架构
- 通过 `ProviderConfigSource` 接口统一
- 支持 JSON 配置（已有）
- 新增 YAML 配置支持
- 按优先级加载（YAML > JSON）

### 3. ✅ 支持同平台多实例
- `providerId` 作为唯一标识（如 `openai-main`, `openai-backup`）
- 每个实例独立配置 API key、base URL、model
- 灵活的启用/禁用控制

### 4. ✅ Spring Boot Starter 规范
- 所有 Bean 在 AutoConfiguration 中通过 `@Bean` 创建
- 使用 `@ConfigurationProperties` 绑定配置
- 使用 `@ConditionalOnXxx` 控制条件创建
- 不使用 `@Component`、`@Service` 等应用层注解

---

## 配置对比

### JSON 配置方式（保持不变）

```json
{
  "providers": [
    {
      "id": "openai-main",
      "type": "openai",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "sk-xxx",
      "model": "gpt-4o",
      "engineType": "spring-ai"
    }
  ]
}
```

### YAML 配置方式（新增）

```yaml
lightr:
  ai:
    providers:
      openai-main:
        type: openai
        base-url: https://api.openai.com/v1
        api-key: ${OPENAI_API_KEY}
        model: gpt-4o
        engine-type: spring-ai
      
      zhipu-prod:
        type: zhipuai
        base-url: https://open.bigmodel.cn/api/paas/v4
        api-key: ${ZHIPU_API_KEY}
        model: glm-4
        engine-type: spring-ai
```

---

## 使用示例

### 代码中使用

```java
@Service
public class MyService {
    
    @Autowired
    private LightAIClient lightAIClient;
    
    public void chat() {
        // 使用 openai-main
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-main")
            .content("Hello")
            .build();
        
        ChatMessage response = lightAIClient.chat(request).block();
        
        // 使用 zhipu-prod
        ChatRequest request2 = ChatRequest.builder()
            .providerId("zhipu-prod")
            .content("你好")
            .build();
        
        ChatMessage response2 = lightAIClient.chat(request2).block();
    }
}
```

---

## 优势

### 1. ✅ 符合现有架构
- 配置通过 `ProviderConfigSource` 统一管理
- 与 `ProviderFactory`、`AIEngineFactory` 无缝集成
- 不破坏现有代码结构

### 2. ✅ 灵活的配置方式
- JSON 文件配置（适合复杂配置、多环境）
- YAML 配置（适合简单配置、Spring Boot 风格）
- 可扩展到数据库、配置中心等

### 3. ✅ 多平台支持
- ChatOptionsBuilder 根据 ChatModel 类型自动适配
- AIEngineFactory 根据 provider type 创建对应 ChatModel
- 易于扩展新平台

### 4. ✅ 生产就绪
- 优雅降级：某个 provider 失败不影响其他
- 配置验证：启动时检查配置有效性
- 动态刷新：支持运行时重新加载配置

---

## 总结

这个设计方案完全基于你的现有架构：

1. **ChatOptionsBuilder**：扩展支持不同的 ChatModel 类型
2. **ProviderConfigSource**：新增 YamlConfigSource 实现，从 application.yml 读取配置
3. **AIEngineFactory**：根据 ProviderConfig 创建对应的 ChatModel
4. **符合 Starter 规范**：所有 Bean 通过 AutoConfiguration 创建

这样既保持了架构的一致性，又提供了灵活的配置方式！
