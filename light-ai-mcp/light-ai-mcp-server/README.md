# light-ai-mcp-server 快速入门

## 简介

`light-ai-mcp-server` 是基于 [MCP（Model Context Protocol）](https://modelcontextprotocol.io) 的服务端自动配置模块，支持将 Spring Bean 中的方法以工具（Tool）形式暴露给 AI 模型调用。

**支持的传输方式：**

| 传输方式 | 说明 | 适用场景 |
|---|---|---|
| `SSE` | Server-Sent Events，默认方式 | 通用 HTTP 场景 |
| `STREAMABLE` | Streamable HTTP，推荐方式 | 现代云环境 |
| `STATELESS` | 无状态 HTTP | 无会话 API 网关 |
| `STDIO` | 标准输入输出 | 本地命令行工具（Claude Desktop 等） |

---

## 引入依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-mcp-server</artifactId>
    <version>${light-ai.version}</version>
</dependency>
```

根据传输方式，还需引入对应的 Web 依赖：

```xml
<!-- SSE / STREAMABLE / STATELESS 传输需要 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>

<!-- STDIO 传输不需要 Web 依赖 -->
```

---

## 定义工具

支持两种注解风格：

### @Tool（Spring AI）

```java
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

@Service
public class WeatherService {

    @Tool(description = "根据城市名称查询当前天气")
    public String getWeather(String city) {
        return city + " 当前天气：晴，25°C";
    }

    @Tool(description = "查询未来 N 天天气预报")
    public String getForecast(String city, int days) {
        return city + " 未来 " + days + " 天：多云转晴";
    }
}
```

**自动扫描机制**：
- 使用 `BeanPostProcessor` 自动扫描所有 Bean 中的 `@Tool` 注解方法
- 自动转换为 `ToolCallbackProvider` 并注册到 MCP Server
- 无需手动配置，开箱即用

### @McpTool（Spring AI Community）

```java
import org.springaicommunity.mcp.annotation.McpTool;
import org.springframework.stereotype.Service;

@Service
public class CalculatorService {

    @McpTool(name = "add", description = "计算两个数之和")
    public int add(int a, int b) {
        return a + b;
    }

    @McpTool(name = "multiply", description = "计算两个数之积")
    public int multiply(int a, int b) {
        return a * b;
    }
}
```

**自动扫描机制**：
- 使用 `BeanPostProcessor` 自动扫描所有 Bean 中的 `@McpTool` 注解方法
- 直接转换为 MCP `ToolSpecification`
- 无需手动配置，开箱即用

> **注意**：同一个 Bean 中不要混用 `@Tool` 和 `@McpTool`。建议在整个项目中统一使用一种注解风格。

---

## 传输方式配置

### SSE（默认）

无需额外配置，开箱即用。

```yaml
lightr:
  ai:
    mcp:
      server:
      	enabled: true
        name: my-mcp-server
        version: 1.0.0
```

默认端点：
- SSE 连接：`GET /sse`
- 消息发送：`POST /message`

自定义端点：

```yaml
lightr:
  ai:
    mcp:
      server:
      	enabled: true
        transport: SSE
        sse:
          base-url: ""
          sse-endpoint: /sse
          sse-message-endpoint: /message
          keep-alive-interval: 30s
```

---

### Streamable HTTP（推荐）

```yaml
lightr:
  ai:
    mcp:
      server:
      	enabled: true
        transport: STREAMABLE
        streamable-http:
          mcp-endpoint: /mcp
          keep-alive-interval: 30s
          disallow-delete: false
```

默认端点：`/mcp`（同时处理 GET / POST / DELETE 请求）

---

### Stateless HTTP

```yaml
lightr:
  ai:
    mcp:
      server:
      	enabled: true
        transport: STATELESS
        stateless:
          mcp-endpoint: /mcp
```

---

### STDIO

```yaml
lightr:
  ai:
    mcp:
      server:
      	enabled: true
        transport: STDIO
```

> `spring.main.web-application-type=none`、`spring.main.banner-mode=off`、控制台日志禁用均**自动生效**，无需手动配置。

打包为可执行 Jar 后，在 Claude Desktop 等客户端中配置：

```json
{
  "mcpServers": {
    "my-server": {
      "command": "java",
      "args": ["-jar", "/path/to/your-app.jar"]
    }
  }
}
```

---

## 服务器模式

默认为同步模式，可切换为异步：

```yaml
lightr:
  ai:
    mcp:
      server:
        type: ASYNC   # SYNC（默认）或 ASYNC
```

---

## 服务器能力配置

```yaml
lightr:
  ai:
    mcp:
      server:
        capabilities:
          tool: true        # 工具调用（默认开启）
          resource: false   # 资源访问（默认关闭）
          prompt: false     # 提示词（默认关闭）
          completion: false # 补全（默认关闭）
          logging: true     # 日志记录（默认开启）
```

---

## 工具注解扫描配置

### @Tool 注解自动扫描

默认启用，自动扫描所有 Bean 中的 `@Tool` 注解方法：

```yaml
lightr:
  ai:
    mcp:
      server:
        tool-annotation-scanner:
          enabled: true  # 默认启用
```

如需禁用自动扫描，改为手动注册：

```yaml
lightr:
  ai:
    mcp:
      server:
        tool-annotation-scanner:
          enabled: false
```

手动注册示例：

```java
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ManualToolConfiguration {

    @Bean
    public ToolCallbackProvider weatherTools(WeatherService weatherService) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(weatherService)
                .build();
    }
}
```

### 工具响应 MIME 类型配置

可为特定工具指定响应内容类型：

```yaml
lightr:
  ai:
    mcp:
      server:
        tool-response-mime-type:
          getImage: "image/png"
          readFile: "text/plain"
          downloadPdf: "application/pdf"
```

---

## 完整配置示例

### SSE 传输（最简配置）

```yaml
lightr:
  ai:
    mcp:
      server:
        name: weather-mcp-server
        version: 1.0.0
```

### Streamable HTTP 传输

```yaml
lightr:
  ai:
    mcp:
      server:
        transport: STREAMABLE
        name: weather-mcp-server
        version: 1.0.0
        type: SYNC
        streamable-http:
          mcp-endpoint: /mcp
        capabilities:
          tools: true
          logging: true
```

### STDIO 传输

```yaml
lightr:
  ai:
    mcp:
      server:
        transport: STDIO
        name: weather-mcp-server
        version: 1.0.0
```

---

## 完整配置属性参考

| 属性 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `lightr.ai.mcp.server.enabled` | boolean | `true` | 是否启用 MCP Server |
| `lightr.ai.mcp.server.name` | String | `MCP Server` | 服务器名称 |
| `lightr.ai.mcp.server.version` | String | `1.0.0` | 服务器版本 |
| `lightr.ai.mcp.server.instructions` | String | `null` | 服务器说明，提供给客户端的交互指引 |
| `lightr.ai.mcp.server.transport` | Enum | `SSE` | 传输方式：`SSE` / `STREAMABLE` / `STATELESS` / `STDIO` |
| `lightr.ai.mcp.server.type` | Enum | `SYNC` | 服务器 API 类型：`SYNC` / `ASYNC` |
| `lightr.ai.mcp.server.request-timeout` | Duration | `20s` | 请求超时时长 |
| `lightr.ai.mcp.server.sse.base-url` | String | `""` | SSE 基础 URL |
| `lightr.ai.mcp.server.sse.sse-endpoint` | String | `/sse` | SSE 连接端点 |
| `lightr.ai.mcp.server.sse.sse-message-endpoint` | String | `/message` | SSE 消息端点 |
| `lightr.ai.mcp.server.sse.keep-alive-interval` | Duration | `30s` | SSE 保活间隔 |
| `lightr.ai.mcp.server.streamable-http.mcp-endpoint` | String | `/mcp` | Streamable HTTP 端点 |
| `lightr.ai.mcp.server.streamable-http.keep-alive-interval` | Duration | `30s` | 保活间隔 |
| `lightr.ai.mcp.server.streamable-http.disallow-delete` | boolean | `false` | 是否禁止 DELETE 请求 |
| `lightr.ai.mcp.server.stateless.mcp-endpoint` | String | `/mcp` | Stateless HTTP 端点 |
| `lightr.ai.mcp.server.capabilities.tool` | boolean | `true` | 是否启用工具能力 |
| `lightr.ai.mcp.server.capabilities.resource` | boolean | `false` | 是否启用资源能力 |
| `lightr.ai.mcp.server.capabilities.prompt` | boolean | `false` | 是否启用提示词能力 |
| `lightr.ai.mcp.server.capabilities.completion` | boolean | `false` | 是否启用补全能力 |
| `lightr.ai.mcp.server.capabilities.logging` | boolean | `true` | 是否启用日志能力 |
| `lightr.ai.mcp.server.tool-annotation-scanner.enabled` | boolean | `true` | 是否启用 @Tool 注解自动扫描 |
| `lightr.ai.mcp.server.tool-response-mime-type.*` | Map | `{}` | 按工具名指定响应 MIME 类型 |

---

## 高级配置

### 禁用特定自动配置

如需完全自定义 MCP Server 配置，可以禁用特定的自动配置：

```yaml
spring:
  autoconfigure:
    exclude:
      - cn.lightr.ai.mcp.server.config.ToolAnnotationScannerAutoConfiguration
      - cn.lightr.ai.mcp.server.annotations.McpServerAnnotationScannerAutoConfiguration
```

### 调试日志

启用 DEBUG 日志查看详细的工具注册过程：

```yaml
logging:
  level:
    cn.lightr.ai.mcp.server: DEBUG
```

---

## 常见问题

### 1. @Tool 和 @McpTool 有什么区别？

| 特性 | @Tool (Spring AI) | @McpTool (Spring AI Community) |
|------|-------------------|--------------------------------|
| 来源 | spring-ai-model | spring-ai-mcp-annotations |
| 通用性 | 可用于非 MCP 场景 | 专为 MCP 设计 |
| 转换方式 | MethodToolCallbackProvider → ToolCallback → ToolSpecification | 直接转换为 ToolSpecification |
| 推荐场景 | 需要在多个场景复用工具 | 仅用于 MCP Server |

### 2. 如何查看已注册的工具？

启用 DEBUG 日志后，启动时会输出：

```
DEBUG c.l.a.m.s.c.ToolAnnotationScannerAutoConfiguration : Registered ToolCallbackProvider for bean 'weatherService' with 2 @Tool methods
INFO  c.l.a.m.s.c.ToolAnnotationScannerAutoConfiguration : Registered 2 ToolCallbackProvider(s) from @Tool annotations
```

### 3. 工具名称冲突如何处理？

如果多个来源定义了同名工具，按以下优先级保留：
1. 先注册的 ToolCallbackProvider
2. 先扫描到的 @Tool 或 @McpTool 方法

建议使用唯一的工具名称避免冲突。

### 4. 如何支持复杂参数类型？

工具方法的参数和返回值必须支持 JSON 序列化：

```java
@Tool(description = "创建用户")
public User createUser(UserRequest request) {
    return new User(request.getName(), request.getEmail());
}

// UserRequest 和 User 必须是可序列化的 POJO
public class UserRequest {
    private String name;
    private String email;
    // getters and setters
}
```
