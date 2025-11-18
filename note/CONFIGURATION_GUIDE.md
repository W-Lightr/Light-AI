# Light AI Starter 配置指南

## 配置文件位置

当其他项目依赖 `light-ai-spring-boot-starter` 后，需要在**用户项目**的 `src/main/resources` 目录下创建配置文件。

### 默认配置文件

默认配置文件路径：`src/main/resources/ai-providers.json`

```
your-project/
├── src/
│   └── main/
│       ├── java/
│       └── resources/
│           └── ai-providers.json  ← 在这里创建配置文件
├── pom.xml
└── ...
```

## 配置方式

### 方式一：使用默认路径

在用户项目的 `src/main/resources/` 目录下创建 `ai-providers.json` 文件，无需额外配置。

### 方式二：自定义配置文件路径

在 `application.yml` 或 `application.properties` 中指定配置文件路径：

**application.yml:**
```yaml
lightr:
  ai:
    enabled: true
    config:
      source: json  # 配置源类型：json, database, nacos
      file: classpath:config/my-ai-providers.json  # 自定义路径
      auto-init: true  # 是否在启动时自动初始化
```

**application.properties:**
```properties
lightr.ai.enabled=true
lightr.ai.config.source=json
lightr.ai.config.file=classpath:config/my-ai-providers.json
lightr.ai.config.auto-init=true
```

### 支持的路径前缀

- `classpath:` - 从类路径加载（推荐）
  - 示例：`classpath:ai-providers.json`
  - 示例：`classpath:config/ai-providers.json`

- `file:` - 从文件系统加载
  - 示例：`file:/etc/ai/providers.json`
  - 示例：`file:C:/config/ai-providers.json`

## 配置文件格式

### 完整配置示例

```json
{
  "providers": [
    {
      "id": "openai",
      "type": "openai",
      "name": "OpenAI",
      "baseUrl": "https://api.openai.com/v1",
      "apiKey": "sk-xxx",
      "model": "gpt-4",
      "enabled": true,
      "timeout": 60000,
      "maxRetries": 3,
      "stream": true,
      "functions": true,
      "vision": true,
      "engineType": "spring-ai",
      "headers": {
        "X-Custom-Header": "value"
      },
      "extra": {
        "organization": "org-xxx"
      }
    }
  ]
}
```

### 配置字段说明

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `id` | String | ✅ | Provider唯一标识符 |
| `type` | String | ✅ | Provider类型（openai, zhipu, anthropic等） |
| `name` | String | ❌ | 显示名称 |
| `baseUrl` | String | ✅ | API基础URL |
| `apiKey` | String | ✅ | API密钥 |
| `model` | String | ✅ | 默认模型名称 |
| `enabled` | Boolean | ❌ | 是否启用（默认true） |
| `timeout` | Integer | ❌ | 超时时间（毫秒，默认60000） |
| `maxRetries` | Integer | ❌ | 最大重试次数（默认3） |
| `stream` | Boolean | ❌ | 是否支持流式响应（默认true） |
| `functions` | Boolean | ❌ | 是否支持函数调用（默认true） |
| `vision` | Boolean | ❌ | 是否支持视觉输入（默认false） |
| `engineType` | String | ❌ | 引擎类型：spring-ai或custom |
| `headers` | Object | ❌ | 自定义HTTP头 |
| `extra` | Object | ❌ | 额外配置参数 |

### 常用Provider配置示例

#### OpenAI
```json
{
  "id": "openai",
  "type": "openai",
  "name": "OpenAI",
  "baseUrl": "https://api.openai.com/v1",
  "apiKey": "sk-xxx",
  "model": "gpt-4",
  "engineType": "spring-ai"
}
```

#### 智谱AI (ZhiPu)
```json
{
  "id": "zhipu",
  "type": "zhipu",
  "name": "智谱AI",
  "baseUrl": "https://open.bigmodel.cn/api/paas/v4",
  "apiKey": "your-api-key",
  "model": "glm-4",
  "engineType": "spring-ai"
}
```

#### Anthropic Claude
```json
{
  "id": "anthropic",
  "type": "anthropic",
  "name": "Claude",
  "baseUrl": "https://api.anthropic.com/v1",
  "apiKey": "sk-ant-xxx",
  "model": "claude-3-opus-20240229",
  "engineType": "spring-ai"
}
```

#### 自定义OpenAI兼容API
```json
{
  "id": "custom-api",
  "type": "openai",
  "name": "自定义API",
  "baseUrl": "https://your-api.com/v1",
  "apiKey": "your-key",
  "model": "custom-model",
  "engineType": "custom"
}
```

## 配置文件管理建议

### 1. 环境隔离

**开发环境：**
```yaml
# application-dev.yml
lightr:
  ai:
    config:
      file: classpath:ai-providers-dev.json
```

**生产环境：**
```yaml
# application-prod.yml
lightr:
  ai:
    config:
      file: file:/etc/ai/providers-prod.json
```

### 2. 敏感信息保护

**方法一：使用环境变量**
```json
{
  "providers": [
    {
      "id": "openai",
      "apiKey": "${OPENAI_API_KEY}",
      ...
    }
  ]
}
```

**方法二：使用Spring配置**
```yaml
lightr:
  ai:
    providers:
      - id: openai
        type: openai
        api-key: ${OPENAI_API_KEY}
```

### 3. 版本控制

- ✅ **提交：** `ai-providers-example.json` （示例文件）
- ❌ **不提交：** `ai-providers.json` （包含真实密钥）

在 `.gitignore` 中添加：
```
ai-providers.json
**/ai-providers-*.json
!**/ai-providers-example.json
```

## 启动检查

启动时会看到以下日志：

```
INFO  c.l.a.a.LightAiAutoConfiguration : Initializing JsonConfigSource with file: classpath:ai-providers.json
INFO  c.l.a.c.c.s.JsonConfigSource      : JSON配置源初始化，配置文件: classpath:ai-providers.json
INFO  c.l.a.c.c.s.JsonConfigSource      : 成功从JSON加载 2 个Provider配置
INFO  c.l.a.a.LightAiAutoConfiguration : Successfully initialized all providers
```

如果看到警告：
```
WARN  c.l.a.c.c.s.JsonConfigSource      : 配置文件不存在: classpath:ai-providers.json
```

说明配置文件未找到，请检查：
1. 文件是否在 `src/main/resources/` 目录下
2. 文件名是否正确
3. 如果自定义了路径，检查 `application.yml` 配置是否正确

## 动态配置更新

如需动态更新配置，可以注入 `DynamicProviderManager`：

```java
@Autowired
private DynamicProviderManager providerManager;

// 刷新配置
providerManager.refresh();
```

## 常见问题

### Q1: 配置文件不存在错误
**问题：** `配置文件不存在: classpath:ai-providers.json`

**解决：**
1. 在用户项目的 `src/main/resources/` 目录下创建 `ai-providers.json`
2. 复制 Starter 中的 `ai-providers-example.json` 作为模板
3. 填写真实的 API Key 和配置

### Q2: 如何禁用配置文件检查？
```yaml
lightr:
  ai:
    config:
      auto-init: false  # 禁用启动时自动初始化
```

### Q3: 如何支持多环境配置？
使用 Spring Profile 机制：
- `ai-providers-dev.json` - 开发环境
- `ai-providers-test.json` - 测试环境
- `ai-providers-prod.json` - 生产环境

```yaml
lightr:
  ai:
    config:
      file: classpath:ai-providers-${spring.profiles.active}.json
```

## 最佳实践

1. **本地开发**：使用 `ai-providers.json` 并添加到 `.gitignore`
2. **CI/CD**：通过环境变量或配置中心注入 API Key
3. **生产环境**：使用 `file:` 协议从安全的文件系统路径加载
4. **密钥管理**：使用 Vault、K8s Secrets 等密钥管理工具
