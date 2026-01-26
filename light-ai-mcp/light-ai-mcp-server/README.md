# Light AI MCP Server Starter

基于 Spring Boot 的 MCP (Model Context Protocol) 服务器启动器，支持多种传输协议和动态服务管理。

## 功能特性

- ✅ 支持多种传输类型：SSE、STDIO、HTTP
- ✅ 配置文件方式配置 MCP 服务
- ✅ 函数式 API 动态注册服务
- ✅ 动态加载和删除 MCP 服务
- ✅ 支持多个 MCP 服务实例
- ✅ 完整的 Spring Boot 自动配置

## 快速开始

### 1. 添加依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-mcp-server</artifactId>
    <version>${light-ai.version}</version>
</dependency>
```

### 2. 配置文件方式

在 `application.yml` 中配置：

```yaml
lightr:
  ai:
    mcp:
      enabled: true
      transport-type: SSE
      sse:
        message-endpoint: /mcp/message
      servers:
        weather:
          enabled: true
          name: Weather Service
          version: 1.0.0
          transport-type: SSE
          capabilities:
            tools: true
            resources: false
            prompts: false
            logging: true
        calculator:
          enabled: true
          name: Calculator Service
          version: 1.0.0
          transport-type: STDIO
```

### 3. 创建工具类

```java
import org.springframework.ai.mcp.Tool;
import org.springframework.stereotype.Component;

@Component
public class WeatherTools {
    
    @Tool
    public String getWeather(String city) {
        return "Weather in " + city + ": Sunny, 25°C";
    }
    
    @Tool
    public String getForecast(String city, int days) {
        return "Forecast for " + city + " (" + days + " days): Mostly sunny";
    }
}
```

### 4. 注册工具到服务

```java
import cn.lightr.ai.mcp.server.manager.McpServerManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class McpServerInitializer implements CommandLineRunner {
    
    @Autowired
    private McpServerManager mcpServerManager;
    
    @Autowired
    private WeatherTools weatherTools;
    
    @Override
    public void run(String... args) {
        // 为已配置的服务添加工具
        if (mcpServerManager.hasServer("weather")) {
            mcpServerManager.removeServer("weather");
            // 重新注册并添加工具
            McpServerProperties.McpServerConfig config = new McpServerProperties.McpServerConfig();
            config.setName("Weather Service");
            config.setVersion("1.0.0");
            config.setTransportType(McpServerProperties.TransportType.SSE);
            
            mcpServerManager.registerServer("weather", config, weatherTools);
        }
    }
}
```

## 函数式 API 使用

### 动态注册服务

```java
import cn.lightr.ai.mcp.server.builder.McpServerBuilder;
import cn.lightr.ai.mcp.server.config.McpServerProperties;
import cn.lightr.ai.mcp.server.manager.McpServerManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DynamicMcpService {
    
    @Autowired
    private McpServerManager mcpServerManager;
    
    public void registerWeatherServer(Object... toolBeans) {
        // 使用 Builder 构建配置
        McpServerBuilder builder = McpServerBuilder.create()
            .name("Dynamic Weather Server")
            .version("2.0.0")
            .transportType(McpServerProperties.TransportType.SSE)
            .sseEndpoint("/mcp/weather")
            .enableTools(true)
            .enableLogging(true)
            .addToolBeans(toolBeans);
        
        // 注册服务
        mcpServerManager.registerServer(
            "dynamic-weather",
            builder.buildConfig(),
            builder.getToolBeans()
        );
    }
    
    public void removeServer(String serverId) {
        mcpServerManager.removeServer(serverId);
    }
}
```

### 完整示例

```java
import cn.lightr.ai.mcp.server.builder.McpServerBuilder;
import cn.lightr.ai.mcp.server.config.McpServerProperties;
import cn.lightr.ai.mcp.server.manager.McpServerManager;
import org.springframework.ai.mcp.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Component;

@SpringBootApplication
public class McpServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(McpServerApplication.class, args);
    }
}

@Component
class CalculatorTools {
    @Tool
    public int add(int a, int b) {
        return a + b;
    }
    
    @Tool
    public int multiply(int a, int b) {
        return a * b;
    }
}

@Component
class McpSetup implements CommandLineRunner {
    
    @Autowired
    private McpServerManager manager;
    
    @Autowired
    private CalculatorTools calculatorTools;
    
    @Override
    public void run(String... args) {
        // 方式1: 使用 Builder API
        McpServerBuilder builder = McpServerBuilder.create()
            .name("Calculator Service")
            .version("1.0.0")
            .transportType(McpServerProperties.TransportType.SSE)
            .sseEndpoint("/mcp/calculator")
            .enableTools(true)
            .enableLogging(true)
            .addToolBean(calculatorTools);
        
        manager.registerServer("calculator", builder.buildConfig(), builder.getToolBeans());
        
        // 方式2: 直接创建配置
        McpServerProperties.McpServerConfig config = new McpServerProperties.McpServerConfig();
        config.setName("Math Service");
        config.setVersion("1.0.0");
        config.setTransportType(McpServerProperties.TransportType.STDIO);
        
        McpServerProperties.Capabilities capabilities = new McpServerProperties.Capabilities();
        capabilities.setTools(true);
        config.setCapabilities(capabilities);
        
        manager.registerServer("math", config, calculatorTools);
    }
}
```

## 配置说明

### 全局配置

| 配置项 | 类型 | 默认值 | 说明 |
|--------|------|--------|------|
| `lightr.ai.mcp.enabled` | boolean | true | 是否启用 MCP 服务 |
| `lightr.ai.mcp.transport-type` | enum | SSE | 默认传输类型：SSE/STDIO/HTTP |
| `lightr.ai.mcp.sse.message-endpoint` | string | /mcp/message | SSE 消息端点 |
| `lightr.ai.mcp.http.endpoint` | string | /mcp/http | HTTP 端点 |
| `lightr.ai.mcp.http.timeout` | int | 30000 | HTTP 超时时间(ms) |

### 服务器能力配置

| 配置项 | 类型 | 默认值 | 说明 |
|--------|------|--------|------|
| `capabilities.tools` | boolean | true | 是否支持工具调用 |
| `capabilities.resources` | boolean | false | 是否支持资源访问 |
| `capabilities.prompts` | boolean | false | 是否支持提示词 |
| `capabilities.logging` | boolean | true | 是否支持日志 |

### 多服务配置

```yaml
lightr:
  ai:
    mcp:
      servers:
        service1:
          enabled: true
          name: Service 1
          version: 1.0.0
          transport-type: SSE
          sse:
            message-endpoint: /mcp/service1
          capabilities:
            tools: true
        service2:
          enabled: true
          name: Service 2
          version: 1.0.0
          transport-type: STDIO
```

## API 文档

### McpServerManager

MCP 服务管理器，用于动态管理服务。

#### 方法

- `registerServer(String serverId, McpServerConfig config, Object... toolBeans)` - 注册服务
- `removeServer(String serverId)` - 移除服务
- `getServer(String serverId)` - 获取服务实例
- `getAllServers()` - 获取所有服务
- `hasServer(String serverId)` - 检查服务是否存在
- `shutdown()` - 关闭所有服务

### McpServerBuilder

流式 API 构建器。

#### 方法

- `name(String name)` - 设置服务名称
- `version(String version)` - 设置版本
- `transportType(TransportType type)` - 设置传输类型
- `sseEndpoint(String endpoint)` - 设置 SSE 端点
- `enableTools(boolean enabled)` - 启用工具能力
- `enableResources(boolean enabled)` - 启用资源能力
- `enablePrompts(boolean enabled)` - 启用提示词能力
- `enableLogging(boolean enabled)` - 启用日志能力
- `addToolBean(Object toolBean)` - 添加工具 Bean
- `addToolBeans(Object... beans)` - 批量添加工具 Bean
- `buildConfig()` - 构建配置
- `getToolBeans()` - 获取工具 Beans

## 传输类型说明

### SSE (Server-Sent Events)

适用于 Web 应用，通过 HTTP 长连接推送消息。

```yaml
transport-type: SSE
sse:
  message-endpoint: /mcp/message
```

### STDIO (Standard Input/Output)

适用于命令行工具和进程间通信。

```yaml
transport-type: STDIO
```

### HTTP

适用于标准 HTTP 请求/响应模式。

```yaml
transport-type: HTTP
http:
  endpoint: /mcp/http
  timeout: 30000
```

## 注意事项

1. 使用 SSE 传输类型时，需要添加 `spring-boot-starter-web` 依赖
2. 工具类需要使用 `@Tool` 注解标记方法
3. 服务名称不能重复，重复注册会替换原有服务
4. 应用关闭时会自动清理所有 MCP 服务

## 许可证

Apache License 2.0
