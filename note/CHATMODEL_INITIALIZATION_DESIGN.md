# ChatModel 初始化架构设计 v2

## 问题分析

### 核心问题

1. **ChatClient 调用方式**：当前使用 `chatClient.prompt(prompt).call().chatResponse()` 调用
2. **多实例同平台问题**：可能注册两个 OpenAI 平台但密钥不同，用 `platform` 作为唯一 key 不合理

### 设计目标

1. 支持 ChatClient 和 ChatModel 两种调用方式
2. 支持同平台多实例（不同密钥/base URL）
3. 与现有 ProviderFactory 架构无缝集成
4. 保持配置简洁优雅

---

## 架构设计

### 1. 核心抽象：ChatModelConfigurer

```java
package cn.lightr.ai.core.config.chatmodel;

import org.springframework.ai.chat.model.ChatModel;

/**
 * ChatModel 配置器接口
 * 负责创建和配置特定平台的 ChatModel 实例
 */
public interface ChatModelConfigurer {
    
    /**
     * 获取唯一标识符（不再是 platform，而是 providerId）
     * 例如：openai-main, openai-backup, zhipu-prod
     */
    String getProviderId();
    
    /**
     * 获取平台类型
     * 例如：openai, zhipuai, anthropic
     */
    String getPlatform();
    
    /**
     * 检查是否支持（是否配置了必要的参数）
     */
    boolean supports();
    
    /**
     * 创建 ChatModel 实例
     */
    ChatModel createChatModel();
    
    /**
     * 优先级（数字越小优先级越高）
     */
    default int getOrder() {
        return 100;
    }
}
```

### 2. 抽象基类：AbstractChatModelConfigurer

```java
package cn.lightr.ai.core.config.chatmodel;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/**
 * ChatModel 配置器抽象基类
 * 提供通用的配置检查和占位符处理
 */
@Slf4j
public abstract class AbstractChatModelConfigurer implements ChatModelConfigurer {
    
    @Autowired
    protected Environment environment;
    
    /**
     * 检查 API Key 是否有效
     */
    protected boolean isValidApiKey(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            return false;
        }
        // 检查是否是未解析的占位符
        if (apiKey.contains("${") && apiKey.contains("}")) {
            log.warn("API key contains unresolved placeholder for provider: {}", getProviderId());
            return false;
        }
        return true;
    }
    
    /**
     * 从 Environment 中读取配置
     */
    protected String getProperty(String key, String defaultValue) {
        return environment.getProperty(key, defaultValue);
    }
    
    /**
     * 从 Environment 中读取配置（必须存在）
     */
    protected String getRequiredProperty(String key) {
        String value = environment.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Required property not found: " + key);
        }
        return value;
    }
}
```

### 3. OpenAI 配置器示例

```java
package cn.lightr.ai.core.config.chatmodel.openai;

import cn.lightr.ai.core.config.chatmodel.AbstractChatModelConfigurer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * OpenAI ChatModel 配置器
 * 支持配置多个 OpenAI 实例
 */
@Slf4j
@Component
@ConditionalOnClass(OpenAiApi.class)
@ConditionalOnProperty(prefix = "lightr.ai.openai", name = "api-key")
public class OpenAiChatModelConfigurer extends AbstractChatModelConfigurer {
    
    private static final String PREFIX = "lightr.ai.openai";
    
    @Override
    public String getProviderId() {
        // 从配置中读取 provider-id，默认为 "openai"
        return getProperty(PREFIX + ".provider-id", "openai");
    }
    
    @Override
    public String getPlatform() {
        return "openai";
    }
    
    @Override
    public boolean supports() {
        String apiKey = getProperty(PREFIX + ".api-key", null);
        return isValidApiKey(apiKey);
    }
    
    @Override
    public ChatModel createChatModel() {
        String apiKey = getRequiredProperty(PREFIX + ".api-key");
        String baseUrl = getProperty(PREFIX + ".base-url", "https://api.openai.com");
        String model = getProperty(PREFIX + ".model", "gpt-4o");
        
        log.info("Creating OpenAI ChatModel for provider: {}", getProviderId());
        
        // 创建 OpenAI API 客户端
        OpenAiApi openAiApi = new OpenAiApi(baseUrl, apiKey);
        
        // 创建默认选项
        OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
            .withModel(model)
            .build();
        
        // 创建 ChatModel
        return new OpenAiChatModel(openAiApi, defaultOptions);
    }
    
    @Override
    public int getOrder() {
        return Integer.parseInt(getProperty(PREFIX + ".order", "100"));
    }
}
```

### 4. 支持多实例的 OpenAI 配置器

```java
package cn.lightr.ai.core.config.chatmodel.openai;

import cn.lightr.ai.core.config.chatmodel.AbstractChatModelConfigurer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.*;

/**
 * OpenAI 多实例配置器
 * 支持从配置文件中读取多个 OpenAI 实例
 */
@Slf4j
@Component
@ConditionalOnClass(OpenAiApi.class)
public class MultiOpenAiChatModelConfigurer {
    
    private final Environment environment;
    private final List<OpenAiInstanceConfigurer> instances = new ArrayList<>();
    
    public MultiOpenAiChatModelConfigurer(Environment environment) {
        this.environment = environment;
    }
    
    @PostConstruct
    public void init() {
        // 从配置中读取所有 OpenAI 实例
        Binder binder = Binder.get(environment);
        Map<String, OpenAiInstanceConfig> configs = new HashMap<>();
        
        try {
            configs = binder.bind("lightr.ai.openai.instances", 
                Map.class).orElse(Collections.emptyMap());
        } catch (Exception e) {
            log.debug("No multiple OpenAI instances configured");
        }
        
        // 为每个实例创建配置器
        configs.forEach((instanceId, config) -> {
            if (config.getApiKey() != null && !config.getApiKey().trim().isEmpty()) {
                instances.add(new OpenAiInstanceConfigurer(instanceId, config));
                log.info("Registered OpenAI instance: {}", instanceId);
            }
        });
    }
    
    public List<OpenAiInstanceConfigurer> getInstances() {
        return instances;
    }
    
    /**
     * 单个 OpenAI 实例配置器
     */
    public static class OpenAiInstanceConfigurer extends AbstractChatModelConfigurer {
        private final String instanceId;
        private final OpenAiInstanceConfig config;
        
        public OpenAiInstanceConfigurer(String instanceId, OpenAiInstanceConfig config) {
            this.instanceId = instanceId;
            this.config = config;
        }
        
        @Override
        public String getProviderId() {
            return "openai-" + instanceId;
        }
        
        @Override
        public String getPlatform() {
            return "openai";
        }
        
        @Override
        public boolean supports() {
            return isValidApiKey(config.getApiKey());
        }
        
        @Override
        public ChatModel createChatModel() {
            log.info("Creating OpenAI ChatModel for instance: {}", instanceId);
            
            OpenAiApi openAiApi = new OpenAiApi(
                config.getBaseUrl() != null ? config.getBaseUrl() : "https://api.openai.com",
                config.getApiKey()
            );
            
            OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
                .withModel(config.getModel() != null ? config.getModel() : "gpt-4o")
                .build();
            
            return new OpenAiChatModel(openAiApi, defaultOptions);
        }
        
        @Override
        public int getOrder() {
            return config.getOrder() != null ? config.getOrder() : 100;
        }
    }
    
    /**
     * OpenAI 实例配置
     */
    public static class OpenAiInstanceConfig {
        private String apiKey;
        private String baseUrl;
        private String model;
        private Integer order;
        
        // Getters and Setters
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public Integer getOrder() { return order; }
        public void setOrder(Integer order) { this.order = order; }
    }
}
```

### 5. ChatModel 注册管理器

```java
package cn.lightr.ai.core.config.chatmodel;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ChatModel 注册管理器
 * 负责发现、初始化和管理所有 ChatModel 实例
 */
@Slf4j
@Component
public class ChatModelRegistry implements InitializingBean {
    
    private final ApplicationContext applicationContext;
    private final ConfigurableListableBeanFactory beanFactory;
    private final Map<String, ChatModel> chatModels = new ConcurrentHashMap<>();
    private final Map<String, ChatModelConfigurer> configurers = new ConcurrentHashMap<>();
    
    public ChatModelRegistry(ApplicationContext applicationContext,
                           ConfigurableListableBeanFactory beanFactory) {
        this.applicationContext = applicationContext;
        this.beanFactory = beanFactory;
    }
    
    @Override
    public void afterPropertiesSet() throws Exception {
        log.info("Initializing ChatModelRegistry");
        discoverAndInitialize();
    }
    
    /**
     * 发现并初始化所有 ChatModel
     */
    private void discoverAndInitialize() {
        // 1. 发现所有 ChatModelConfigurer Bean
        Map<String, ChatModelConfigurer> configurerBeans = 
            applicationContext.getBeansOfType(ChatModelConfigurer.class);
        
        List<ChatModelConfigurer> sortedConfigurers = new ArrayList<>(configurerBeans.values());
        sortedConfigurers.sort(Comparator.comparingInt(ChatModelConfigurer::getOrder));
        
        // 2. 初始化每个支持的配置器
        for (ChatModelConfigurer configurer : sortedConfigurers) {
            try {
                if (!configurer.supports()) {
                    log.debug("Skipping unsupported ChatModel configurer: {}", 
                        configurer.getProviderId());
                    continue;
                }
                
                String providerId = configurer.getProviderId();
                ChatModel chatModel = configurer.createChatModel();
                
                // 注册到内部 Map
                chatModels.put(providerId, chatModel);
                configurers.put(providerId, configurer);
                
                // 注册为 Spring Bean（使用 providerId 作为 Bean 名称）
                String beanName = "chatModel_" + providerId.replace("-", "_");
                beanFactory.registerSingleton(beanName, chatModel);
                
                log.info("Registered ChatModel for provider: {} (platform: {})", 
                    providerId, configurer.getPlatform());
                    
            } catch (Exception e) {
                log.error("Failed to initialize ChatModel for provider: {}", 
                    configurer.getProviderId(), e);
            }
        }
        
        log.info("ChatModelRegistry initialized with {} models", chatModels.size());
    }
    
    /**
     * 根据 providerId 获取 ChatModel
     */
    public ChatModel getChatModel(String providerId) {
        return chatModels.get(providerId);
    }
    
    /**
     * 根据平台类型获取所有 ChatModel
     */
    public List<ChatModel> getChatModelsByPlatform(String platform) {
        List<ChatModel> result = new ArrayList<>();
        configurers.forEach((providerId, configurer) -> {
            if (configurer.getPlatform().equals(platform)) {
                result.add(chatModels.get(providerId));
            }
        });
        return result;
    }
    
    /**
     * 获取所有 providerId
     */
    public Set<String> getAllProviderIds() {
        return new HashSet<>(chatModels.keySet());
    }
    
    /**
     * 获取所有平台类型
     */
    public Set<String> getAllPlatforms() {
        Set<String> platforms = new HashSet<>();
        configurers.values().forEach(c -> platforms.add(c.getPlatform()));
        return platforms;
    }
}
```

---

## 配置示例

### application.yml - 单实例配置

```yaml
lightr:
  ai:
    openai:
      provider-id: openai-main  # 可选，默认为 "openai"
      api-key: ${OPENAI_API_KEY}
      base-url: https://api.openai.com
      model: gpt-4o
      order: 100
    
    zhipuai:
      provider-id: zhipu-prod
      api-key: ${ZHIPU_API_KEY}
      model: glm-4
```

### application.yml - 多实例配置

```yaml
lightr:
  ai:
    openai:
      instances:
        main:
          api-key: ${OPENAI_API_KEY_MAIN}
          base-url: https://api.openai.com
          model: gpt-4o
          order: 100
        
        backup:
          api-key: ${OPENAI_API_KEY_BACKUP}
          base-url: https://api.openai.com
          model: gpt-4o-mini
          order: 200
        
        azure:
          api-key: ${AZURE_OPENAI_API_KEY}
          base-url: https://your-resource.openai.azure.com
          model: gpt-4
          order: 300
```

---

## 使用示例

### 1. 在 SpringAIEngine 中使用

```java
// 修改构造函数，接收 providerId 而不是 name
public SpringAIEngine(String providerId, ChatModel chatModel) {
    this.providerId = providerId;
    this.chatModel = chatModel;
    this.chatClient = ChatClient.builder(chatModel).build();
    this.chatOptionsBuilder = new ChatOptionsBuilder();
}

@Override
public String getName() {
    return providerId;  // 返回 providerId
}
```

### 2. 在 ProviderFactory 中集成

```java
@Component
public class ProviderFactory {
    
    private final ChatModelRegistry chatModelRegistry;
    // ... other dependencies
    
    public Provider createProvider(ProviderConfig config) {
        String providerId = config.getProviderId();
        
        // 从 ChatModelRegistry 获取对应的 ChatModel
        ChatModel chatModel = chatModelRegistry.getChatModel(providerId);
        
        if (chatModel != null) {
            // 使用 SpringAIEngine 包装
            AIEngine engine = new SpringAIEngine(providerId, chatModel);
            return new Provider(providerId, engine);
        }
        
        // 回退到其他引擎类型...
        return null;
    }
}
```

### 3. 直接使用 ChatModelRegistry

```java
@Service
public class MyService {
    
    @Autowired
    private ChatModelRegistry chatModelRegistry;
    
    public void doSomething() {
        // 获取特定 provider 的 ChatModel
        ChatModel mainModel = chatModelRegistry.getChatModel("openai-main");
        ChatModel backupModel = chatModelRegistry.getChatModel("openai-backup");
        
        // 获取所有 OpenAI 平台的 ChatModel
        List<ChatModel> openaiModels = chatModelRegistry.getChatModelsByPlatform("openai");
    }
}
```

---

## 关键改进点

### 1. **providerId 替代 platform**
- ✅ 支持同平台多实例
- ✅ 每个实例都有唯一标识
- ✅ 配置更灵活

### 2. **与现有架构无缝集成**
- ✅ `ChatModelRegistry` 自动发现并注册
- ✅ `ProviderFactory` 通过 `providerId` 查找 `ChatModel`
- ✅ `SpringAIEngine` 使用 `ChatClient` 封装调用

### 3. **ChatClient 调用方式**
- ✅ 在 `SpringAIEngine` 构造时创建 `ChatClient`
- ✅ 使用 `chatClient.prompt(prompt).call().chatResponse()` 调用
- ✅ 流式调用使用 `chatClient.prompt(prompt).stream().chatResponse()`

### 4. **优雅降级**
- ✅ 某个实例初始化失败不影响其他实例
- ✅ 支持运行时动态检查 `supports()`
- ✅ 自动跳过无效配置

---

## 实现步骤

1. ✅ 创建 `ChatModelConfigurer` 接口
2. ✅ 创建 `AbstractChatModelConfigurer` 基类
3. ✅ 实现 `OpenAiChatModelConfigurer` 单实例版本
4. ✅ 实现 `MultiOpenAiChatModelConfigurer` 多实例版本
5. ✅ 实现 `ChatModelRegistry` 管理器
6. ⏳ 修改 `SpringAIEngine` 使用 `providerId`
7. ⏳ 修改 `ProviderFactory` 集成 `ChatModelRegistry`
8. ⏳ 添加 ZhiPuAI、Anthropic 等其他平台配置器
9. ⏳ 更新配置示例和文档
10. ⏳ 编写单元测试

---

## 总结

这个设计方案解决了你提出的两个核心问题：

1. **ChatClient 调用**：在 `SpringAIEngine` 中使用 `chatClient.prompt(prompt).call().chatResponse()`
2. **多实例支持**：使用 `providerId` 替代 `platform`，支持注册多个相同平台但不同配置的实例

同时保持了架构的优雅性和扩展性！
