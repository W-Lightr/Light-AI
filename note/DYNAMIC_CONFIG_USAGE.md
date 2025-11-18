# 动态配置使用指南

## 概述

Light AI Starter支持从多种数据源动态加载Provider配置，并提供手动刷新功能。

## 核心功能

1. **多数据源支持**：JSON文件（默认）、数据库、配置中心等
2. **手动刷新**：调用方法重新加载配置，无需重启应用
3. **增量更新**：智能对比配置变化，只更新变化的Provider
4. **用户扩展**：实现接口即可自定义配置源

## 快速开始

### 1. 使用JSON文件配置（默认）

#### 创建配置文件

在`src/main/resources/`下创建`ai-providers.json`：

```json
{
  "providers": [
    {
      "id": "openai-gpt4",
      "type": "openai",
      "model": "gpt-4",
      "baseUrl": "https://api.openai.com",
      "apiKey": "${OPENAI_API_KEY}",
      "enabled": true,
      "extra": {
        "engineType": "spring-ai"
      }
    },
    {
      "id": "deepseek",
      "type": "openai",
      "model": "deepseek-chat",
      "baseUrl": "https://api.deepseek.com",
      "apiKey": "${DEEPSEEK_API_KEY}",
      "enabled": true,
      "extra": {
        "engineType": "spring-ai"
      }
    }
  ]
}
```

#### application.yml配置

```yaml
lightr:
  ai:
    config:
      source: json  # 配置源类型（默认）
      file: classpath:ai-providers.json  # 配置文件路径
```

### 2. 手动刷新配置

```java
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    
    @Autowired
    private DynamicProviderManager providerManager;
    
    /**
     * 刷新所有Provider配置
     * POST /api/admin/refresh-providers
     */
    @PostMapping("/refresh-providers")
    public ResponseEntity<String> refreshProviders() {
        try {
            providerManager.refresh();
            return ResponseEntity.ok("配置刷新成功");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("刷新失败: " + e.getMessage());
        }
    }
    
    /**
     * 刷新单个Provider
     * POST /api/admin/refresh-provider/{id}
     */
    @PostMapping("/refresh-provider/{id}")
    public ResponseEntity<String> refreshProvider(@PathVariable String id) {
        try {
            providerManager.refreshProvider(id);
            return ResponseEntity.ok("Provider刷新成功: " + id);
        } catch (Exception e) {
            return ResponseEntity.status(500).body("刷新失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取所有配置源
     */
    @GetMapping("/config-sources")
    public List<String> getConfigSources() {
        return providerManager.getConfigSourceNames();
    }
}
```

### 3. 使用场景

#### 场景1：修改模型名称

1. 修改JSON文件中的模型名称：
```json
{
  "id": "openai-gpt4",
  "model": "gpt-4-turbo"  // 从gpt-4改为gpt-4-turbo
}
```

2. 调用刷新接口：
```bash
curl -X POST http://localhost:8080/api/admin/refresh-providers
```

3. 无需重启，立即生效！

#### 场景2：添加新模型

1. 在JSON文件中添加新配置：
```json
{
  "providers": [
    // ... 原有配置
    {
      "id": "claude-3",
      "type": "anthropic",
      "model": "claude-3-opus",
      "apiKey": "${ANTHROPIC_API_KEY}",
      "enabled": true
    }
  ]
}
```

2. 刷新配置：
```bash
curl -X POST http://localhost:8080/api/admin/refresh-providers
```

3. 新模型立即可用！

#### 场景3：禁用模型

1. 设置`enabled`为`false`：
```json
{
  "id": "openai-gpt4",
  "enabled": false  // 禁用
}
```

2. 刷新配置后，该Provider将被移除

## 自定义配置源

### 实现数据库配置源

```java
@Component
@ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "database")
public class DatabaseConfigSource implements ProviderConfigSource {
    
    @Autowired
    private ProviderConfigRepository repository;
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        // 从数据库加载
        return repository.findAllEnabled();
    }
    
    @Override
    public String getSourceName() {
        return "database";
    }
    
    @Override
    public int getPriority() {
        return 50;  // 优先级高于JSON（100）
    }
}
```

### 数据库表设计

```sql
CREATE TABLE ai_provider_config (
    id VARCHAR(50) PRIMARY KEY,
    type VARCHAR(50) NOT NULL,
    model VARCHAR(100) NOT NULL,
    base_url VARCHAR(255),
    api_key VARCHAR(255),
    enabled BOOLEAN DEFAULT TRUE,
    extra_config JSON,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 示例数据
INSERT INTO ai_provider_config (id, type, model, base_url, api_key, enabled, extra_config)
VALUES ('openai-gpt4', 'openai', 'gpt-4', 'https://api.openai.com', 'sk-xxx', true, '{"engineType":"spring-ai"}');
```

### Repository接口

```java
public interface ProviderConfigRepository extends JpaRepository<ProviderConfigEntity, String> {
    
    @Query("SELECT p FROM ProviderConfigEntity p WHERE p.enabled = true")
    List<ProviderConfig> findAllEnabled();
}
```

### 使用数据库配置

```yaml
lightr:
  ai:
    config:
      source: database  # 使用数据库配置源
```

### 实现配置中心集成

```java
@Component
@ConditionalOnProperty(name = "lightr.ai.config.source", havingValue = "nacos")
public class NacosConfigSource implements ProviderConfigSource {
    
    @Autowired
    private ConfigService configService;
    
    @Value("${lightr.ai.config.nacos.dataId}")
    private String dataId;
    
    @Value("${lightr.ai.config.nacos.group}")
    private String group;
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        try {
            String content = configService.getConfig(dataId, group, 5000);
            // 解析JSON配置
            ObjectMapper mapper = new ObjectMapper();
            ProvidersConfig config = mapper.readValue(content, ProvidersConfig.class);
            return config.getProviders();
        } catch (Exception e) {
            log.error("从Nacos加载配置失败", e);
            return Collections.emptyList();
        }
    }
    
    @Override
    public String getSourceName() {
        return "nacos";
    }
}
```

## 配置优先级

当有多个配置源时，按优先级合并：

```java
// 优先级：数字越小越高
DatabaseConfigSource: priority = 50   // 最高优先级
JsonConfigSource: priority = 100       // 默认优先级
NacosConfigSource: priority = 150      // 最低优先级
```

同一个Provider ID，高优先级的配置会覆盖低优先级的。

## 定时刷新（可选）

如果需要定时自动刷新，可以使用Spring的`@Scheduled`：

```java
@Component
public class ProviderConfigScheduler {
    
    @Autowired
    private DynamicProviderManager providerManager;
    
    /**
     * 每10分钟刷新一次配置
     */
    @Scheduled(fixedRate = 600000)
    public void refreshConfig() {
        try {
            log.info("定时刷新Provider配置");
            providerManager.refresh();
        } catch (Exception e) {
            log.error("定时刷新失败", e);
        }
    }
}
```

启用定时任务：

```java
@SpringBootApplication
@EnableScheduling  // 启用定时任务
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
```

## 监控和日志

### 查看刷新日志

```
2025-01-17 10:00:00 INFO  [DynamicProviderManager] 开始刷新Providers配置...
2025-01-17 10:00:00 INFO  [JsonConfigSource] 成功从JSON加载 3 个Provider配置
2025-01-17 10:00:01 INFO  [DynamicProviderManager] 更新Provider: openai-gpt4
2025-01-17 10:00:01 INFO  [ProviderFactory] 重新加载Provider: openai-gpt4
2025-01-17 10:00:02 INFO  [DynamicProviderManager] Providers刷新完成，当前共 3 个
```

### 添加刷新事件监听

```java
@Component
public class ProviderRefreshListener {
    
    @EventListener
    public void onProviderRefresh(ProviderRefreshEvent event) {
        log.info("Provider配置已刷新: added={}, modified={}, removed={}",
            event.getAdded(),
            event.getModified(),
            event.getRemoved());
        
        // 发送通知、记录审计日志等
    }
}
```

## 最佳实践

### 1. 安全性

```yaml
# 使用环境变量存储敏感信息
lightr:
  ai:
    config:
      file: file:/etc/lightr-ai/providers.json  # 外部文件
```

```json
{
  "providers": [
    {
      "apiKey": "${OPENAI_API_KEY}"  // 从环境变量读取
    }
  ]
}
```

### 2. 配置验证

```java
@Component
public class ProviderConfigValidator implements ProviderConfigSource {
    
    private final ProviderConfigSource delegate;
    
    @Override
    public List<ProviderConfig> loadConfigs() {
        List<ProviderConfig> configs = delegate.loadConfigs();
        
        // 验证配置
        for (ProviderConfig config : configs) {
            if (!config.isValid()) {
                log.warn("无效的配置: {}", config.getId());
                continue;
            }
            validatedConfigs.add(config);
        }
        
        return validatedConfigs;
    }
}
```

### 3. 配置备份

```java
@Component
public class ConfigBackupService {
    
    @Autowired
    private ProviderRegistry registry;
    
    public void backup() {
        List<ProviderConfig> configs = registry.getAll();
        // 备份到文件或数据库
        saveBackup(configs);
    }
    
    public void restore(String backupId) {
        List<ProviderConfig> configs = loadBackup(backupId);
        // 恢复配置
        providerManager.refresh();
    }
}
```

## 故障排查

### 问题1：刷新后配置未生效

**检查**：
1. 查看日志确认配置是否成功加载
2. 确认Provider ID是否正确
3. 检查配置文件格式是否正确

### 问题2：数据库配置源未生效

**检查**：
1. 确认`lightr.ai.config.source=database`
2. 检查数据库连接
3. 确认ProviderConfigRepository正确注入

### 问题3：刷新失败

**常见原因**：
- 配置文件格式错误
- API Key无效
- 网络连接问题
- 依赖的Bean未初始化

## 总结

通过`DynamicProviderManager.refresh()`方法，你可以在运行时动态更新AI模型配置，无需重启应用。这对于：

- 快速切换模型
- 动态调整参数
- 添加/删除Provider
- 故障恢复

都非常有用。结合数据库或配置中心，可以实现完全的动态配置管理。
