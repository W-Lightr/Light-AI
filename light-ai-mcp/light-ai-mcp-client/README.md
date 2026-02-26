# Light AI MCP Client

基于 Spring AI 的 Model Context Protocol (MCP) 客户端 Spring Boot Starter，提供开箱即用的 MCP 客户端功能。

## 特性

- 🚀 **开箱即用**：自动配置，添加依赖即可使用
- 🔌 **多传输协议**：支持 STDIO、SSE、Streamable HTTP 等多种传输方式
- 🔄 **同步/异步**：支持同步和异步两种客户端模式
- ⚙️ **灵活配置**：支持 YAML/Properties 配置和 JSON 配置文件
- 🛠️ **工具回调**：自动注册 MCP 工具为 Spring AI 函数回调
- 🔧 **易于扩展**：支持自定义客户端配置

## 快速开始

### 0.示例

```java
@RestController("test")
public class TestController {
    @Autowired
    private LightAIClient lightAIClient;
    @Autowired
    private List<McpSyncClient> mcpSyncClients;

    @Autowired
    private SyncMcpToolCallbackProvider toolCallbackProvider;


    @RequestMapping("chat")
    public String chat(String userMessage) {
        List<ToolCallback> list = Arrays.stream(toolCallbackProvider.getToolCallbacks()).toList();
        ChatRequest request = ChatRequest.builder()
                .providerId("openai")
                .messages(List.of(ReqMessage.user(userMessage)))
                .temperature(0.7)
                .toolCallbacks(list)
                .build();

        return lightAIClient.chat(request)
                .map(msg -> msg.getChoices().get(0).getMessage().getContent())
                .block();
    }
}

```



### 1. 添加依赖

```xml
<dependency>
    <groupId>cn.lightr.ai</groupId>
    <artifactId>light-ai-mcp-client</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

### 2. 配置 MCP 客户端

#### 方式一：使用 YAML 配置（推荐）

```yaml
lightr:
  ai:
    mcp:
      client:
        enabled: true
        name: my-mcp-client
        version: 1.0.0
        type: SYNC  # 或 ASYNC
        request-timeout: 30s
        
        # STDIO 传输配置
        stdio:
          connections:
            filesystem:
              command: npx
              args:
                - -y
                - "@modelcontextprotocol/server-filesystem"
                - /path/to/directory
              env:
                DEBUG: "true"
```

#### 方式二：使用 JSON 配置文件

创建 `src/main/resources/mcp-servers.json`：

```json
{
  "mcpServers": {
    "filesystem": {
      "command": "npx",
      "args": [
        "-y",
        "@modelcontextprotocol/server-filesystem",
        "/Users/username/Desktop"
      ]
    },
    "git": {
      "command": "npx",
      "args": [
        "-y",
        "@modelcontextprotocol/server-git"
      ]
    }
  }
}
```

然后在 `application.yml` 中引用：

```yaml
lightr:
  ai:
    mcp:
      client:
        stdio:
          servers-configuration: classpath:mcp-servers.json
```

### 3. 使用 MCP 客户端

```java
@Service
public class McpService {
    
    @Autowired
    private McpSyncClient mcpClient;  // 或 McpAsyncClient
    
    public void listTools() {
        // 列出所有可用工具
        ListToolsResult tools = mcpClient.listTools();
        tools.tools().forEach(tool -> {
            System.out.println("Tool: " + tool.name());
            System.out.println("Description: " + tool.description());
        });
    }
    
    public void callTool(String toolName, Map<String, Object> arguments) {
        // 调用工具
        CallToolResult result = mcpClient.callTool(
            new CallToolRequest(toolName, arguments)
        );
        System.out.println("Result: " + result.content());
    }
}
```

## 传输协议配置

### STDIO 传输

STDIO 传输通过标准输入输出与 MCP 服务器通信，适用于本地进程。

```yaml
lightr:
  ai:
    mcp:
      client:
        stdio:
          connections:
            server1:
              command: /path/to/server
              args:
                - --port=8080
                - --mode=production
              env:
                API_KEY: your-api-key
                DEBUG: "true"
```

**跨平台配置示例**（自动检测操作系统）：

```java
@Bean
@ConditionalOnMissingBean(McpSyncClient.class)
public McpSyncClient mcpClient() {
    ServerParameters stdioParams;
    
    if (isWindows()) {
        // Windows: 使用 cmd.exe /c
        var winArgs = new ArrayList<>(Arrays.asList(
            "/c", "npx", "-y", "@modelcontextprotocol/server-filesystem", "target"));
        stdioParams = ServerParameters.builder("cmd.exe")
                .args(winArgs)
                .build();
    } else {
        // Linux/Mac: 直接执行
        stdioParams = ServerParameters.builder("npx")
                .args("-y", "@modelcontextprotocol/server-filesystem", "target")
                .build();
    }
    
    return McpClient.sync(new StdioClientTransport(stdioParams, McpJsonMapper.createDefault()))
            .requestTimeout(Duration.ofSeconds(10))
            .build()
            .initialize();
}

private static boolean isWindows() {
    return System.getProperty("os.name").toLowerCase().contains("win");
}
```

### SSE 传输

Server-Sent Events (SSE) 传输适用于远程 HTTP 服务器。

```yaml
lightr:
  ai:
    mcp:
      client:
        sse:
          connections:
            server1:
              url: http://localhost:8080
              sse-endpoint: /sse  # 可选，默认为 /sse
            mcp-hub:
              url: http://localhost:3000
              sse-endpoint: /mcp-hub/sse/cf9ec4527e3c4a2cbb149a85ea45ab01
```

**URL 分割说明**：
- 完整 URL: `http://localhost:3000/mcp-hub/sse/token123`
- 分割为:
  - `url`: `http://localhost:3000`
  - `sse-endpoint`: `/mcp-hub/sse/token123`

### Streamable HTTP 传输

适用于支持流式 HTTP 的 MCP 服务器。

```yaml
lightr:
  ai:
    mcp:
      client:
        streamable-http:
          connections:
            server1:
              url: http://localhost:8083
              endpoint: /mcp
```

## 配置属性说明

### 通用配置

| 属性 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `lightr.ai.mcp.client.enabled` | Boolean | `true` | 是否启用 MCP 客户端 |
| `lightr.ai.mcp.client.name` | String | `mcp-client` | 客户端名称 |
| `lightr.ai.mcp.client.version` | String | `1.0.0` | 客户端版本 |
| `lightr.ai.mcp.client.type` | Enum | `SYNC` | 客户端类型：`SYNC` 或 `ASYNC` |
| `lightr.ai.mcp.client.request-timeout` | Duration | `20s` | 请求超时时间 |
| `lightr.ai.mcp.client.initialized` | Boolean | `true` | 是否自动初始化 |
| `lightr.ai.mcp.client.root-change-notification` | Boolean | `true` | 是否启用根配置变更通知 |
| `lightr.ai.mcp.client.toolcallback.enabled` | Boolean | `true` | 是否启用工具回调 |

### STDIO 配置

| 属性 | 类型 | 说明 |
|------|------|------|
| `lightr.ai.mcp.client.stdio.servers-configuration` | Resource | JSON 配置文件路径 |
| `lightr.ai.mcp.client.stdio.connections.<name>.command` | String | 服务器命令 |
| `lightr.ai.mcp.client.stdio.connections.<name>.args` | List | 命令参数 |
| `lightr.ai.mcp.client.stdio.connections.<name>.env` | Map | 环境变量 |

### SSE 配置

| 属性 | 类型 | 说明 |
|------|------|------|
| `lightr.ai.mcp.client.sse.connections.<name>.url` | String | 服务器 URL |
| `lightr.ai.mcp.client.sse.connections.<name>.sse-endpoint` | String | SSE 端点路径 |

### Streamable HTTP 配置

| 属性 | 类型 | 说明 |
|------|------|------|
| `lightr.ai.mcp.client.streamable-http.connections.<name>.url` | String | 服务器 URL |
| `lightr.ai.mcp.client.streamable-http.connections.<name>.endpoint` | String | 端点路径 |

## 高级用法

### 与 Spring AI 集成

MCP 客户端会自动将 MCP 工具注册为 Spring AI 的函数回调，可以直接在 AI 对话中使用：

```java
@Service
public class AiChatService {
    
    @Autowired
    private ChatClient chatClient;
    
    public String chat(String message) {
        return chatClient.prompt()
                .user(message)
                .call()
                .content();
    }
}
```

AI 模型会自动调用已注册的 MCP 工具来完成任务。

### 多服务器配置

可以同时配置多个 MCP 服务器：

```yaml
lightr:
  ai:
    mcp:
      client:
        stdio:
          connections:
            filesystem:
              command: npx
              args: ["-y", "@modelcontextprotocol/server-filesystem", "/data"]
            git:
              command: npx
              args: ["-y", "@modelcontextprotocol/server-git"]
            database:
              command: /usr/local/bin/mcp-db-server
              args: ["--db=postgresql"]
```

### 异步客户端

使用异步客户端处理高并发场景：

```yaml
lightr:
  ai:
    mcp:
      client:
        type: ASYNC
```

```java
@Service
public class AsyncMcpService {
    
    @Autowired
    private McpAsyncClient mcpAsyncClient;
    
    public CompletableFuture<ListToolsResult> listToolsAsync() {
        return mcpAsyncClient.listTools();
    }
    
    public CompletableFuture<CallToolResult> callToolAsync(
            String toolName, 
            Map<String, Object> arguments) {
        return mcpAsyncClient.callTool(
            new CallToolRequest(toolName, arguments)
        );
    }
}
```

### 自定义客户端配置

实现 `McpSyncClientConfigurer` 或 `McpAsyncClientConfigurer` 接口：

```java
@Configuration
public class CustomMcpConfig {
    
    @Bean
    public McpSyncClientConfigurer customConfigurer() {
        return builder -> builder
                .requestTimeout(Duration.ofSeconds(30))
                .rootsChangeNotification(true);
    }
}
```

## 常见 MCP 服务器

### 官方服务器

- **filesystem**: 文件系统操作
  ```bash
  npx -y @modelcontextprotocol/server-filesystem <directory>
  ```

- **git**: Git 仓库操作
  ```bash
  npx -y @modelcontextprotocol/server-git
  ```

- **github**: GitHub API 操作
  ```bash
  npx -y @modelcontextprotocol/server-github
  ```

- **postgres**: PostgreSQL 数据库操作
  ```bash
  npx -y @modelcontextprotocol/server-postgres <connection-string>
  ```

### 配置示例

```yaml
lightr:
  ai:
    mcp:
      client:
        stdio:
          connections:
            filesystem:
              command: npx
              args:
                - -y
                - "@modelcontextprotocol/server-filesystem"
                - /home/user/documents
            github:
              command: npx
              args:
                - -y
                - "@modelcontextprotocol/server-github"
              env:
                GITHUB_TOKEN: ${GITHUB_TOKEN}
```

## 故障排查

### 问题：客户端无法连接到服务器

**检查项**：
1. 确认服务器命令路径正确
2. 检查命令参数是否完整
3. 验证环境变量是否设置
4. 查看日志输出

**解决方案**：
```yaml
# 启用调试日志
logging:
  level:
    cn.lightr.ai.mcp: DEBUG
    org.springframework.ai.mcp: DEBUG
```

### 问题：Windows 下 npx 命令失败

**原因**：Windows 需要通过 `cmd.exe /c` 执行 npx 命令。

**解决方案**：
```yaml
lightr:
  ai:
    mcp:
      client:
        stdio:
          connections:
            filesystem:
              command: cmd.exe
              args:
                - /c
                - npx
                - -y
                - "@modelcontextprotocol/server-filesystem"
                - C:\Users\username\Documents
```

### 问题：工具回调未生效

**检查项**：
1. 确认 `toolcallback.enabled` 为 `true`
2. 检查是否有 `FunctionCallbackContext` Bean
3. 验证 MCP 客户端是否正确初始化

**解决方案**：
```yaml
lightr:
  ai:
    mcp:
      client:
        toolcallback:
          enabled: true
```

## 环境隔离

使用 Spring Profile 实现不同环境的配置：

```yaml
# application-dev.yml
lightr:
  ai:
    mcp:
      client:
        stdio:
          servers-configuration: classpath:mcp-servers-dev.json

# application-prod.yml
lightr:
  ai:
    mcp:
      client:
        stdio:
          servers-configuration: file:/etc/mcp/servers-prod.json
```

## 安全建议

⚠️ **重要**：
1. 不要将包含敏感信息的配置文件提交到版本控制
2. 使用环境变量存储 API 密钥和令牌
3. 限制文件系统服务器的访问路径
4. 定期更新 MCP 服务器版本



