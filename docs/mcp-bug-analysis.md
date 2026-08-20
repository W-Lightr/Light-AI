# Bug 核实报告 — MCP 管理界面后端三条问题

> 针对提交者提出的三个问题，逐条对照 `McpServerManager.java` / `McpServerInfoService.java` 源码核实，并给出修复方案。

---

## Bug 1：McpServerInfoService 看不到动态添加的服务器

### 源码证据

**`McpServerInfoService` 构造函数（第 55-63 行）：**

```java
public McpServerInfoService(ClientType clientType,
        List<McpSyncClient> syncClients,       // ← Spring 注入的初始快照
        List<McpAsyncClient> asyncClients,     // ← Spring 注入的初始快照
        McpServerManager serverManager) {
    this.syncClients = syncClients != null ? syncClients : Collections.emptyList();
    this.asyncClients = asyncClients != null ? asyncClients : Collections.emptyList();
    // ...
}
```

这两个 `List` 是 Spring 在构造时一次性注入的，只包含 **启动时已存在的 Bean**。

**`getAllServerInfo()`（第 69-78 行）：**

```java
public List<McpServerInfo> getAllServerInfo() {
    if (clientType == ClientType.SYNC) {
        return syncClients.stream()          // ← 遍历构造时的快照
                .map(this::buildSyncServerInfo)
                .collect(Collectors.toList());
    } else {
        return asyncClients.stream()         // ← 遍历构造时的快照
                .map(this::buildAsyncServerInfo)
                .collect(Collectors.toList());
    }
}
```

**而 `McpServerManager` 维护的是独立 map（第 65-68 行）：**

```java
private final Map<String, McpSyncClient> syncClientMap = new ConcurrentHashMap<>();
private final Map<String, McpAsyncClient> asyncClientMap = new ConcurrentHashMap<>();
```

`McpServerManager.addServer()` 只往自己的 `syncClientMap` 里 put，**不会**往 Spring 的 `List<McpSyncClient>` 里加。所以 `McpServerInfoService` 永远看不到动态添加的服务器。

### 核实结论

**确认存在。** `McpServerInfoService` 持有的是构造时的静态快照，与 `McpServerManager` 的运行时 map 是两套独立数据结构。

### 修复方案

在 `McpServerInfoService` 中，用 `serverManager.getAllSyncClients()` / `serverManager.getAsyncClients()` 替代静态 list：

```java
// 修复前（BUG）
public List<McpServerInfo> getAllServerInfo() {
    return syncClients.stream()
            .map(this::buildSyncServerInfo)
            .collect(Collectors.toList());
}

// 修复后
public List<McpServerInfo> getAllServerInfo() {
    if (clientType == ClientType.SYNC) {
        return serverManager.getAllSyncClients().stream()
                .map(this::buildSyncServerInfo)
                .collect(Collectors.toList());
    } else {
        return serverManager.getAllAsyncClients().stream()
                .map(this::buildAsyncServerInfo)
                .collect(Collectors.toList());
    }
}
```

> 注：`McpServerManager` 已有 `getAllSyncClients()` / `getAllAsyncClients()` 方法，直接调用即可，无需额外开发。

---

## Bug 2：createAsyncClient() 构造 Implementation 漏传 serverName

### 源码证据

**`createSyncClient`（第 647-652 行）— 传 3 个参数：**

```java
private McpSyncClient createSyncClient(String serverName, McpClientTransport transport) {
    McpSchema.Implementation clientInfo = new McpSchema.Implementation(
            connectedClientName(commonProperties.getName(), serverName),  // ① name = "mcp-client - serverName"
            serverName,                                                    // ② version = serverName
            commonProperties.getVersion()                                   // ③ version
    );
```

**`createAsyncClient`（第 676-680 行）— 只传 2 个参数：**

```java
private McpAsyncClient createAsyncClient(String serverName, McpClientTransport transport) {
    McpSchema.Implementation clientInfo = new McpSchema.Implementation(
            connectedClientName(commonProperties.getName(), serverName),  // ① name = "mcp-client - serverName"
            commonProperties.getVersion()                                   // ② version ← 少了 serverName 参数！
    );
```

对比一目了然：ASYNC 版本少了第 2 个参数 `serverName`。

** downstream 影响链：**

```
createAsyncClient()
  → Implementation(name="mcp-client - xxx", version="1.0.0")
  → extractServerName(client):
       clientInfo.name() → "mcp-client - xxx"
       lastIndexOf(" - ") → 找到分隔符
       substring(12) → "xxx" ← 这里碰巧能解析到
       
  → extractServerName(client):
       clientInfo.name() → "mcp-client"        ← 没有 " - serverName"
       lastIndexOf(" - ") → 找不到
       return "Unknown"
```

等一下——让我重新确认。`extractServerName` 是从 `name` 字段解析。如果 name 是 `"mcp-client"`（没有 ` - serverName`），那 `lastIndexOf(" - ")` 返回 -1，走 `return name`，返回 `"mcp-client"` 而不是 `"Unknown"`。

让我再仔细看：

```java
private String extractServerName(McpAsyncClient client) {
    try {
        McpSchema.Implementation clientInfo = client.getClientInfo();
        if (clientInfo != null && clientInfo.name() != null) {
            String name = clientInfo.name();
            int dashIndex = name.lastIndexOf(" - ");
            return dashIndex > 0 ? name.substring(dashIndex + 3) : name;
            //                                      ^^^^^^^^^^
            //                         如果找不到 " - "，直接返回完整 name
        }
    } catch (Exception e) {
        logger.warn("Failed to extract server name from async client", e);
    }
    return "Unknown";
}
```

所以实际表现是：
- ASYNC 模式下的 `extractServerName` 返回 `"mcp-client"`（client name），而不是具体的 server name
- 这会导致：
  - 服务器列表里所有 ASYNC 服务器都叫 `"mcp-client"`
  - `isServerExists("xxx")` 找不到（因为 map key 是真实的 serverName，但 extract 出来的是 client name）
  - 后续所有按名称查找的操作全部失效

### 核实结论

**确认存在，但影响比提交者描述的更具体：** 不是返回 `"Unknown"`，而是返回 `"mcp-client"`（client 名称），导致所有 ASYNC 服务器名称冲突、按名查找全部失效。

### 修复方案

补上缺失的第 2 个参数：

```java
// 修复前（BUG）
private McpAsyncClient createAsyncClient(String serverName, McpClientTransport transport) {
    McpSchema.Implementation clientInfo = new McpSchema.Implementation(
            connectedClientName(commonProperties.getName(), serverName),
            commonProperties.getVersion()          // ← 漏了 serverName
    );

// 修复后
private McpAsyncClient createAsyncClient(String serverName, McpClientTransport transport) {
    McpSchema.Implementation clientInfo = new McpSchema.Implementation(
            connectedClientName(commonProperties.getName(), serverName),
            serverName,                             // ← 补上，与 createSyncClient 一致
            commonProperties.getVersion()
    );
```

---

## Bug 3：addServer() 无法区分"重名"和"连接失败"

### 源码证据

**`addServer()`（第 282-324 行）：**

```java
public boolean addServer(String serverName, TransportFactory transportFactory) {
    // 路径 A：重名 → 直接 return false，不抛异常
    if (isServerExists(serverName)) {
        logger.warn("Server {} already exists", serverName);
        return false;                          // ← 静默失败，无错误信息
    }

    try {
        // 路径 B：连接/初始化失败 → 抛异常，内部 catch 后 return false
        McpClientTransport transport = transportFactory.create();  // 可能抛异常
        // ...
        client.initialize();                   // 可能抛异常
        // ...
        return true;
    } catch (Exception e) {
        logger.error("Failed to add server: {}", serverName, e);
        // 清理...
        return false;                          // ← 异常被吞掉，调用方拿不到原因
    }
}
```

两种情况都 `return false`，调用方无法区分：

| 实际原因 | 调用方看到 | 能否区分 |
|---------|-----------|---------|
| 服务器名已存在 | `false` | ❌ |
| transport 创建失败 | `false` | ❌ |
| `initialize()` 超时/拒绝 | `false` | ❌ |

### 核实结论

**确认存在。** 调用方只能拿到 `false`，无法向用户展示有意义的错误信息。

### 修复方案

**方案 A：加 pre-check（业务层处理，不修改上游）**

```java
// 在业务层（McpServerService）先查重名，给出明确错误
if (serverManager.isServerExists(name)) {
    throw new IllegalArgumentException("服务器 '" + name + "' 已存在");
}

// 连接异常会被 try-catch 捕获，转为可读错误
try {
    boolean added = serverManager.addServer(name, factory);
    if (!added) {
        throw new IllegalStateException("添加失败（可能是并发冲突）");
    }
} catch (Exception e) {
    throw new RuntimeException("连接 MCP 服务器失败: " + e.getMessage(), e);
}
```

优点：不修改上游 `McpServerManager` 代码。
缺点：`addServer` 内部已经做了 `isServerExists` 检查（第 283 行），pre-check 有竞态条件（两个并发请求同时通过 `isServerExists` 检查后，第二个会失败）。

**方案 B：修改上游 `addServer()`，区分错误类型（推荐）**

```java
// 定义错误类型
public enum AddServerError {
    ALREADY_EXISTS,      // 服务器名重复
    TRANSPORT_FAILED,    // transport 创建失败
    INIT_FAILED,         // 初始化失败
    UNKNOWN              // 其他
}

// 修改方法签名
public AddServerResult addServer(String serverName, TransportFactory transportFactory) {
    if (isServerExists(serverName)) {
        return AddServerResult.failed(AddServerError.ALREADY_EXISTS, "Server already exists");
    }

    try {
        McpClientTransport transport = transportFactory.create();
        // ...
        client.initialize();
        return AddServerResult.success(serverName);
    } catch (Exception e) {
        AddServerError error = classifyError(e);
        return AddServerResult.failed(error, e.getMessage());
    }
}
```

优点：调用方可以精确判断失败原因，前端给出对应提示。
缺点：修改上游接口，需要回归测试。

---

## 汇总

| # | Bug | 确认？ | 严重程度 | 推荐修复 |
|---|-----|:------:|---------|---------|
| 1 | `McpServerInfoService` 只看启动快照，动态服务器不可见 | ✅ 确认 | **高** — 管理界面核心功能受阻 | 改 `McpServerInfoService`，用 `serverManager.getAllSyncClients()` 替代静态 list |
| 2 | `createAsyncClient` 漏传 `serverName` 参数 | ✅ 确认 | **中** — ASYNC 模式下所有服务器名称冲突 | 补上 `serverName` 参数，与 sync 版本对齐 |
| 3 | `addServer` 吞异常、不区分错误类型 | ✅ 确认 | **中** — 用户看不到有意义的错误提示 | 短期：业务层 pre-check + try-catch；长期：修改上游返回结构化错误 |
