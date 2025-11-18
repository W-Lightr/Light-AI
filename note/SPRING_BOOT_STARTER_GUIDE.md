# Spring Boot Starter 自动配置指南

## 问题：为什么不能用 @Component？

作为 Spring Boot Starter（被其他项目依赖的库），简单的 `@Component` 注解**不会生效**，因为：

1. **包扫描问题**：其他项目使用你的Starter时，默认只扫描自己包下的类
2. **依赖隔离**：Starter的类不在使用方的扫描路径中

## 正确的做法：Spring Boot 自动配置

### 1. 自动配置类

**文件**: `src/main/java/cn/lightr/ai/autoconfigure/LightAiAutoConfiguration.java`

```java
@Slf4j
@AutoConfiguration                              // 标记为自动配置类
@ConditionalOnClass(LightAIClient.class)        // 只有类路径有这个类才生效
@EnableConfigurationProperties(LightAiProperties.class)  // 启用配置属性
@ComponentScan(basePackages = "cn.lightr.ai")   // 扫描我们的包
public class LightAiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean    // 如果用户没有自定义，使用我们的
    public ProviderRegistry providerRegistry() {
        return new ProviderRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public LightAIClient lightAIClient(AIEngineRegistry aiEngineRegistry,
                                      ProviderRegistry providerRegistry) {
        return new LightAIClient(aiEngineRegistry, providerRegistry);
    }
    
    // ... 其他Bean配置
}
```

### 2. 配置属性类

**文件**: `src/main/java/cn/lightr/ai/autoconfigure/LightAiProperties.java`

```java
@Data
@ConfigurationProperties(prefix = "lightr.ai")
public class LightAiProperties {
    
    private boolean enabled = true;
    
    private Config config = new Config();
    
    @Data
    public static class Config {
        private String source = "json";
        private String file = "classpath:ai-providers.json";
        private boolean autoInit = true;
    }
}
```

### 3. 自动配置注册

**文件**: `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

```
cn.lightr.ai.autoconfigure.LightAiAutoConfiguration
```

这个文件告诉 Spring Boot：
- 在应用启动时自动加载 `LightAiAutoConfiguration`
- 不需要用户手动 `@Import` 或 `@ComponentScan`

## 工作原理

### 启动流程

```
1. 用户项目启动
   ↓
2. Spring Boot 扫描所有 jar 中的
   META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
   ↓
3. 发现 LightAiAutoConfiguration
   ↓
4. 检查 @ConditionalOnClass(LightAIClient.class)
   - 类路径有这个类吗？有 → 继续
   ↓
5. 加载 @EnableConfigurationProperties(LightAiProperties.class)
   - 从 application.yml 读取 lightr.ai.* 配置
   ↓
6. 执行 @Bean 方法
   - 创建 ProviderRegistry
   - 创建 AIEngineFactory
   - 创建 LightAIClient
   - ...
   ↓
7. 自动初始化完成
   ↓
8. 用户可以直接 @Autowired LightAIClient
```

### 条件注解说明

#### @ConditionalOnClass
```java
@ConditionalOnClass(LightAIClient.class)
```
**含义**：只有当类路径中存在 `LightAIClient` 类时，才激活这个配置。

**用途**：防止在没有引入依赖时报错。

#### @ConditionalOnMissingBean
```java
@Bean
@ConditionalOnMissingBean
public ProviderRegistry providerRegistry() {
    return new ProviderRegistry();
}
```
**含义**：只有当 Spring 容器中没有 `ProviderRegistry` Bean 时，才创建。

**用途**：允许用户自定义实现覆盖默认配置。

#### @ConditionalOnProperty
```java
@Bean
@ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "json", matchIfMissing = true)
public JsonConfigSource jsonConfigSource(LightAiProperties properties) {
    return new JsonConfigSource(properties.getConfig().getFile());
}
```
**含义**：
- 当 `lightr.ai.config.source=json` 时生效
- `matchIfMissing = true`：如果配置不存在，也生效（默认）

**用途**：根据配置动态启用不同的配置源。

## 用户使用方式

### 1. 添加依赖

```xml
<dependency>
    <groupId>cn.lightr</groupId>
    <artifactId>light-ai-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. 配置（可选）

**application.yml**:
```yaml
lightr:
  ai:
    enabled: true
    config:
      source: json
      file: classpath:ai-providers.json
      auto-init: true
```

### 3. 直接使用

```java
@Service
public class MyService {
    
    @Autowired
    private LightAIClient client;  // 自动注入，无需额外配置
    
    public String chat(String message) {
        ChatRequest request = ChatRequest.builder()
            .providerId("openai-gpt4")
            .messages(List.of(new ChatMessage("user", message)))
            .build();
        
        return client.chat(request).block().getContent();
    }
}
```

**关键**：用户不需要：
- ❌ 手动 `@ComponentScan("cn.lightr.ai")`
- ❌ 手动 `@Import(LightAiAutoConfiguration.class)`
- ❌ 手动创建任何 Bean

全部由 Starter 自动完成！

## Bean 创建顺序

```
1. ProviderRegistry (配置注册表)
   ↓
2. AIEngineRegistry (引擎注册表)
   ↓
3. AIEngineFactory (引擎工厂)
   ↓
4. ProviderFactory (Provider工厂，依赖上面3个)
   ↓
5. JsonConfigSource (配置源，依赖 LightAiProperties)
   ↓
6. DynamicProviderManager (动态管理器，依赖 ConfigSource + ProviderFactory)
   - 自动调用 refresh() 初始化所有 Provider
   ↓
7. LightAIClient (用户入口，依赖 Registry)
```

Spring 会自动按依赖关系排序，保证初始化顺序正确。

## 移除 @Component 的修改

### 之前（错误）

```java
@Component  // ❌ 在Starter中不会被扫描到
public class AIEngineFactory {
    // ...
}
```

### 之后（正确）

```java
// ✅ 不使用 @Component，由 AutoConfiguration 创建
public class AIEngineFactory {
    // ...
}
```

```java
// 在 LightAiAutoConfiguration 中
@Bean
@ConditionalOnMissingBean
public AIEngineFactory aiEngineFactory() {
    return new AIEngineFactory();
}
```

## 用户自定义配置

### 场景1：替换默认实现

用户想用自己的 `ProviderFactory`：

```java
@Configuration
public class MyAiConfiguration {
    
    @Bean
    public ProviderFactory myProviderFactory(/* 依赖 */) {
        return new MyCustomProviderFactory();
    }
}
```

因为有 `@ConditionalOnMissingBean`，Starter 的默认实现不会生效。

### 场景2：添加自定义配置源

用户想从数据库加载配置：

```java
@Component
public class DatabaseConfigSource implements ProviderConfigSource {
    
    @Autowired
    private ProviderRepository repository;
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        return repository.findAllEnabled();
    }
    
    @Override
    public String getSourceName() {
        return "database";
    }
    
    @Override
    public int getPriority() {
        return 50;  // 高于JSON
    }
}
```

`DynamicProviderManager` 会自动发现并使用这个配置源（通过 `List<ProviderConfigSource>` 注入）。

### 场景3：禁用自动配置

```yaml
lightr:
  ai:
    enabled: false
```

或者在主类上：

```java
@SpringBootApplication(exclude = LightAiAutoConfiguration.class)
public class MyApplication {
    // ...
}
```

## 配置元数据（IDE支持）

创建 `src/main/resources/META-INF/spring-configuration-metadata.json`：

```json
{
  "properties": [
    {
      "name": "lightr.ai.enabled",
      "type": "java.lang.Boolean",
      "description": "Whether to enable Light AI Starter",
      "defaultValue": true
    },
    {
      "name": "lightr.ai.config.source",
      "type": "java.lang.String",
      "description": "Configuration source type (json, database, nacos)",
      "defaultValue": "json"
    },
    {
      "name": "lightr.ai.config.file",
      "type": "java.lang.String",
      "description": "JSON configuration file path",
      "defaultValue": "classpath:ai-providers.json"
    }
  ]
}
```

**作用**：
- IDE 自动补全配置
- 配置提示和文档
- 类型检查

## 最佳实践

### 1. 使用条件注解

```java
@Bean
@ConditionalOnMissingBean  // 允许用户自定义
@ConditionalOnClass(SomeClass.class)  // 只在有依赖时生效
@ConditionalOnProperty(name = "feature.enabled")  // 可配置开关
public SomeService someService() {
    return new SomeService();
}
```

### 2. 提供默认配置

```java
@Bean
@ConditionalOnMissingBean
public JsonConfigSource jsonConfigSource(LightAiProperties properties) {
    // 默认实现
    return new JsonConfigSource(properties.getConfig().getFile());
}
```

### 3. 日志输出

```java
@Bean
public LightAIClient lightAIClient(...) {
    log.info("Initializing LightAIClient");
    return new LightAIClient(...);
}
```

帮助用户了解 Starter 的初始化过程。

### 4. 优雅的失败

```java
@Bean
public DynamicProviderManager dynamicProviderManager(...) {
    DynamicProviderManager manager = new DynamicProviderManager(...);
    
    try {
        manager.refresh();
        log.info("Successfully initialized all providers");
    } catch (Exception e) {
        log.error("Failed to initialize providers", e);
        // 不抛出异常，允许应用继续启动
    }
    
    return manager;
}
```

## 测试自动配置

### 1. 单元测试

```java
@SpringBootTest
class LightAiAutoConfigurationTest {
    
    @Autowired(required = false)
    private LightAIClient client;
    
    @Test
    void testAutoConfiguration() {
        assertNotNull(client, "LightAIClient should be auto-configured");
    }
}
```

### 2. 条件测试

```java
@SpringBootTest(properties = "lightr.ai.enabled=false")
class LightAiDisabledTest {
    
    @Autowired(required = false)
    private LightAIClient client;
    
    @Test
    void testDisabled() {
        assertNull(client, "LightAIClient should not be created when disabled");
    }
}
```

## 总结

### @Component vs @Bean

| 方式 | 使用场景 | 问题 |
|------|---------|------|
| @Component | 应用内部的类 | Starter中不会被扫描到 |
| @Bean | Starter中的类 | 通过AutoConfiguration正确注册 |

### Starter开发核心

1. ✅ 创建 `@AutoConfiguration` 类
2. ✅ 使用 `@Bean` 创建组件
3. ✅ 使用条件注解控制Bean创建
4. ✅ 注册到 `AutoConfiguration.imports` 文件
5. ✅ 提供 `@ConfigurationProperties` 配置
6. ✅ 允许用户自定义覆盖

这样，用户只需添加依赖，就能自动享受所有功能！
